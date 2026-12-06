// The iPhone's notifications over Bluetooth LE (Apple Notification Center Service): a GATT channel to the paired
// iPhone that hands Notification Source and Data Source values to a callback and writes Control Point. It knows
// ANCS's UUIDs only; Kotlin reads and writes the protocol. Windows keeps the link up (GattSession.MaintainConnection)
// and the iPhone must be paired over LE (le_pairing.cc).
#include "winrt_rt.h"

namespace {

using Data = void (*)(int channel, const BYTE *data, int length);

constexpr GUID ANCS = {0x7905f431, 0xb5ce, 0x4e99, {0xa4, 0x0f, 0x4b, 0x1e, 0x12, 0x2d, 0x00, 0xd0}};
constexpr GUID NOTIFICATION_SOURCE = {0x9fbf120d, 0x6301, 0x42d9, {0x8c, 0x58, 0x25, 0xe6, 0x99, 0xa2, 0x1d, 0xbd}};
constexpr GUID CONTROL_POINT = {0x69d1d8f3, 0x45e1, 0x49a8, {0x98, 0x21, 0x9b, 0xbd, 0xfd, 0xaa, 0xd9, 0xd9}};
constexpr GUID DATA_SOURCE = {0x22eac6e9, 0x24d6, 0x4bb5, {0xbe, 0x44, 0xb3, 0x6a, 0xce, 0x7c, 0x7b, 0xfb}};
constexpr int CACHED = 0, UNCACHED = 1, NOTIFY = 1;

enum Outcome { OPEN = 0, NO_DEVICE = 1, UNREACHABLE = 2, REFUSED = 3 };

struct Channel {
    IInspectable *device = nullptr, *session = nullptr;
    ble::IGattCharacteristic *source = nullptr, *data = nullptr;
    ble::IGattCharacteristic3 *control = nullptr;
    ble::EventToken sourceToken{}, dataToken{};
};

// A GATT result's status, with its ATT error in the second byte.
int detail(ble::IGattResult *result) {
    int status = 0;
    BYTE att = 0;
    result->get_Status(&status);
    ble::IReferenceByte *error = nullptr;
    if (SUCCEEDED(result->get_ProtocolError(&error)) && error) error->get_Value(&att);
    rt::release(error);
    return status | (att << 8);
}

// The first item of a GATT result's list, as [iid]; [status] its result's detail.
HRESULT first(ble::IAsyncOperation *op, REFIID iid, void **out, int *status) {
    ble::IGattResult *result = nullptr;
    HRESULT hr = rt::await(op, &result);
    if (FAILED(hr)) return hr;
    *status = detail(result);
    ble::IVectorView *items = nullptr;
    unsigned size = 0;
    if (*status == 0) hr = result->get_Items(&items);
    if (SUCCEEDED(hr) && items) items->get_Size(&size);
    IInspectable *item = nullptr;
    if (SUCCEEDED(hr) && size > 0) hr = items->GetAt(0, &item);
    if (SUCCEEDED(hr) && item) hr = item->QueryInterface(iid, out);
    else if (SUCCEEDED(hr) && *status == 0) *status = -1;
    rt::release(item);
    rt::release(items);
    rt::release(result);
    return hr;
}

// [device]'s ANCS service, from Windows' cache or over the air (which brings the link up); [status] -1 when it has none.
HRESULT serviceOf(IInspectable *device, int cacheMode, ble::IGattDeviceService3 **service, int *status) {
    ble::IBluetoothLEDevice3 *device3 = nullptr;
    ble::IAsyncOperation *op = nullptr;
    HRESULT hr = device->QueryInterface(ble::IID_BluetoothLEDevice3, reinterpret_cast<void **>(&device3));
    if (SUCCEEDED(hr)) hr = device3->GetGattServicesForUuidWithCacheModeAsync(ANCS, cacheMode, &op);
    if (SUCCEEDED(hr)) hr = first(op, ble::IID_GattDeviceService3, reinterpret_cast<void **>(service), status);
    rt::release(device3);
    return hr;
}

// The paired LE device [id] if it has ANCS, kept in [device]; see [serviceOf].
HRESULT ancsOf(HSTRING id, int cacheMode, IInspectable **device, ble::IGattDeviceService3 **service, int *status) {
    ble::IBluetoothLEDeviceStatics *statics = nullptr;
    ble::IAsyncOperation *op = nullptr;
    HRESULT hr = rt::factory(L"Windows.Devices.Bluetooth.BluetoothLEDevice", ble::IID_BluetoothLEDeviceStatics, &statics);
    if (SUCCEEDED(hr)) hr = statics->FromIdAsync(id, &op);
    if (SUCCEEDED(hr)) hr = rt::await(op, device);
    if (SUCCEEDED(hr) && !*device) hr = E_FAIL;
    if (SUCCEEDED(hr)) hr = serviceOf(*device, cacheMode, service, status);
    rt::release(statics);
    if (FAILED(hr) || *status != 0) rt::release(*device);
    return hr;
}

HRESULT characteristic(ble::IGattDeviceService3 *service, GUID uuid, REFIID iid, void **out, int *status) {
    ble::IAsyncOperation *op = nullptr;
    HRESULT hr = service->GetCharacteristicsForUuidWithCacheModeAsync(uuid, UNCACHED, &op);
    return SUCCEEDED(hr) ? first(op, iid, out, status) : hr;
}


// Hands [characteristic]'s notified values to [callback] as [channel], then asks the iPhone for them.
HRESULT subscribe(ble::IGattCharacteristic *characteristic, int channel, Data callback, ble::EventToken *token,
        int *status) {
    auto *on = rt::handler(ble::IID_ValueChangedHandler, [channel, callback](IInspectable *, IInspectable *args) {
        auto *changed = reinterpret_cast<ble::IGattValueChangedEventArgs *>(args);
        ble::IBuffer *buffer = nullptr;
        ble::IBufferByteAccess *bytes = nullptr;
        BYTE *data = nullptr;
        UINT32 length = 0;
        if (SUCCEEDED(changed->get_CharacteristicValue(&buffer)) && SUCCEEDED(buffer->get_Length(&length)) &&
                SUCCEEDED(buffer->QueryInterface(ble::IID_BufferByteAccess, reinterpret_cast<void **>(&bytes))) &&
                SUCCEEDED(bytes->Buffer(&data)))
            callback(channel, data, static_cast<int>(length));
        rt::release(bytes);
        rt::release(buffer);
    });
    HRESULT hr = characteristic->add_ValueChanged(on, token);
    on->Release();
    ble::IGattCharacteristic3 *char3 = nullptr;
    ble::IAsyncOperation *op = nullptr;
    ble::IGattResult *result = nullptr;
    if (SUCCEEDED(hr)) hr = characteristic->QueryInterface(ble::IID_GattCharacteristic3, reinterpret_cast<void **>(&char3));
    if (SUCCEEDED(hr)) hr = char3->WriteClientCharacteristicConfigurationDescriptorWithResultAsync(NOTIFY, &op);
    if (SUCCEEDED(hr)) hr = rt::await(op, &result);
    if (SUCCEEDED(hr)) *status = detail(result);
    rt::release(result);
    rt::release(char3);
    return hr;
}

void close(Channel *channel) {
    if (channel->source) channel->source->remove_ValueChanged(channel->sourceToken);
    if (channel->data) channel->data->remove_ValueChanged(channel->dataToken);
    rt::release(channel->source);
    rt::release(channel->data);
    rt::release(channel->control);
    rt::release(channel->session);
    rt::release(channel->device);
    delete channel;
}

// The first paired LE device that has ANCS, from the cache first (no radio), then over the air.
HRESULT findAncs(IInspectable **device, ble::IGattDeviceService3 **service, int *outcome) {
    ble::IVectorView *list = nullptr;
    HRESULT hr = rt::endpoints(true, &list);
    unsigned size = 0;
    if (SUCCEEDED(hr)) list->get_Size(&size);
    *outcome = NO_DEVICE;
    for (int cacheMode : {CACHED, UNCACHED}) {
        for (unsigned i = 0; SUCCEEDED(hr) && i < size && !*service; i++) {
            IInspectable *info = nullptr;
            ble::IDeviceInformationPairing *pairing = nullptr;
            ble::IDeviceInformationPairing2 *pairing2 = nullptr;
            boolean paired = false;
            HSTRING id = nullptr;
            int status = -1;
            if (SUCCEEDED(list->GetAt(i, &info)) && SUCCEEDED(rt::pairingOf(info, &pairing, &pairing2)) &&
                    SUCCEEDED(pairing->get_IsPaired(&paired)) && paired &&
                    SUCCEEDED(reinterpret_cast<ble::IDeviceInformation *>(info)->get_Id(&id)))
                // One that does not answer is no iPhone out of reach: it may be any paired device, as a controller switched
                // off. The iPhone out of reach is the one the cache gives, which cpw_ancs_open then fails to reach.
                ancsOf(id, cacheMode, device, service, &status);
            if (id) rt::load()->drop(id);
            rt::release(pairing2);
            rt::release(pairing);
            rt::release(info);
        }
        if (*service) break;
    }
    rt::release(list);
    if (*service) *outcome = OPEN;
    return hr;
}

} // namespace

// Opens the channel to the paired iPhone: 0 open, with [handle] set; 1 no paired LE device with ANCS; 2 one found but
// out of reach (asleep, away: try again later); 3 the iPhone refused the subscription, [detail] its status and ATT
// error; a negative HRESULT for a Windows failure. [callback] gets channel 0 (Notification Source) and 1 (Data Source).
extern "C" __declspec(dllexport) int cpw_ancs_open(Data callback, int *detail, void **handle) {
    *handle = nullptr;
    *detail = 0;
    if (!rt::load()) return E_NOINTERFACE;
    auto *channel = new Channel();
    ble::IGattDeviceService3 *service = nullptr;
    int outcome = NO_DEVICE, status = 0;
    HRESULT hr = findAncs(&channel->device, &service, &outcome);
    ble::IBluetoothLEDevice4 *device4 = nullptr;
    IInspectable *deviceId = nullptr;
    ble::IGattSessionStatics *sessions = nullptr;
    ble::IGattSession *session = nullptr;
    ble::IAsyncOperation *op = nullptr;
    if (SUCCEEDED(hr) && outcome == OPEN) {
        hr = channel->device->QueryInterface(ble::IID_BluetoothLEDevice4, reinterpret_cast<void **>(&device4));
        if (SUCCEEDED(hr)) hr = device4->get_BluetoothDeviceId(&deviceId);
        if (SUCCEEDED(hr)) hr = rt::factory(L"Windows.Devices.Bluetooth.GenericAttributeProfile.GattSession", ble::IID_GattSessionStatics, &sessions);
        if (SUCCEEDED(hr)) hr = sessions->FromDeviceIdAsync(deviceId, &op);
        if (SUCCEEDED(hr)) hr = rt::await(op, &channel->session);
        if (SUCCEEDED(hr)) hr = channel->session->QueryInterface(ble::IID_GattSession, reinterpret_cast<void **>(&session));
        if (SUCCEEDED(hr)) hr = session->put_MaintainConnection(true);
        // The service found before the session is stale under it (its calls cancel): asked again, over the air. A query
        // before the link is up fails as unreachable at once and only starts it, so it is asked again while it comes:
        // up to 16 s, as an iPhone nobody else had a link to took (2026-12-06).
        rt::release(service);
        for (int tries = 0; SUCCEEDED(hr) && tries < 8; tries++) {
            if (tries > 0) Sleep(2000);
            rt::release(service);
            hr = serviceOf(channel->device, UNCACHED, &service, &status);
            if (SUCCEEDED(hr) && (status & 0xFF) != 1) break;
        }
        if (SUCCEEDED(hr) && status == 0) hr = characteristic(service, NOTIFICATION_SOURCE, ble::IID_GattCharacteristic, reinterpret_cast<void **>(&channel->source), &status);
        if (SUCCEEDED(hr) && status == 0) hr = characteristic(service, DATA_SOURCE, ble::IID_GattCharacteristic, reinterpret_cast<void **>(&channel->data), &status);
        if (SUCCEEDED(hr) && status == 0) hr = characteristic(service, CONTROL_POINT, ble::IID_GattCharacteristic3, reinterpret_cast<void **>(&channel->control), &status);
        // Data Source first, so no answer comes before its listener.
        if (SUCCEEDED(hr) && status == 0) hr = subscribe(channel->data, 1, callback, &channel->dataToken, &status);
        if (SUCCEEDED(hr) && status == 0) hr = subscribe(channel->source, 0, callback, &channel->sourceToken, &status);
        if (SUCCEEDED(hr) && status != 0) outcome = (status & 0xFF) == 1 ? UNREACHABLE : REFUSED;
    }
    *detail = status;
    rt::release(session);
    rt::release(sessions);
    rt::release(deviceId);
    rt::release(device4);
    rt::release(service);
    if (FAILED(hr) || outcome != OPEN) {
        close(channel);
        return FAILED(hr) ? hr : outcome;
    }
    *handle = channel;
    return OPEN;
}

// Writes [data] to Control Point with a response; the result's status, with the ATT error in its second byte, or a
// negative HRESULT.
extern "C" __declspec(dllexport) int cpw_ancs_write(void *handle, const BYTE *data, int length) {
    auto *channel = static_cast<Channel *>(handle);
    if (!channel || !rt::load()) return E_POINTER;
    ble::IBufferFactory *buffers = nullptr;
    ble::IBuffer *buffer = nullptr;
    ble::IBufferByteAccess *bytes = nullptr;
    ble::IAsyncOperation *op = nullptr;
    ble::IGattResult *result = nullptr;
    BYTE *target = nullptr;
    HRESULT hr = rt::factory(L"Windows.Storage.Streams.Buffer", ble::IID_BufferFactory, &buffers);
    if (SUCCEEDED(hr)) hr = buffers->Create(static_cast<UINT32>(length), &buffer);
    if (SUCCEEDED(hr)) hr = buffer->put_Length(static_cast<UINT32>(length));
    if (SUCCEEDED(hr)) hr = buffer->QueryInterface(ble::IID_BufferByteAccess, reinterpret_cast<void **>(&bytes));
    if (SUCCEEDED(hr)) hr = bytes->Buffer(&target);
    if (SUCCEEDED(hr)) CopyMemory(target, data, length);
    if (SUCCEEDED(hr)) hr = channel->control->WriteValueWithResultAsync(buffer, &op);
    if (SUCCEEDED(hr)) hr = rt::await(op, &result, 10000);
    int status = SUCCEEDED(hr) ? detail(result) : hr;
    rt::release(result);
    rt::release(bytes);
    rt::release(buffer);
    rt::release(buffers);
    return status;
}

extern "C" __declspec(dllexport) void cpw_ancs_close(void *handle) {
    if (handle && rt::load()) close(static_cast<Channel *>(handle));
}

// Unpairs every paired LE device that has ANCS in Windows' cache: the iPhone, whatever its LE side is named; [count]
// how many went.
extern "C" __declspec(dllexport) int cpw_ancs_unpair(int *count) {
    *count = 0;
    if (!rt::load()) return E_NOINTERFACE;
    ble::IVectorView *list = nullptr;
    unsigned size = 0;
    HRESULT hr = rt::endpoints(true, &list);
    if (SUCCEEDED(hr)) list->get_Size(&size);
    for (unsigned i = 0; SUCCEEDED(hr) && i < size; i++) {
        IInspectable *info = nullptr, *device = nullptr;
        ble::IDeviceInformationPairing *pairing = nullptr;
        ble::IDeviceInformationPairing2 *pairing2 = nullptr;
        ble::IGattDeviceService3 *service = nullptr;
        ble::IAsyncOperation *op = nullptr;
        ble::IStatusResult *result = nullptr;
        boolean paired = false;
        HSTRING id = nullptr;
        int status = -1, unpaired = -1;
        if (SUCCEEDED(list->GetAt(i, &info)) && SUCCEEDED(rt::pairingOf(info, &pairing, &pairing2)) &&
                SUCCEEDED(pairing->get_IsPaired(&paired)) && paired &&
                SUCCEEDED(reinterpret_cast<ble::IDeviceInformation *>(info)->get_Id(&id)) &&
                SUCCEEDED(ancsOf(id, CACHED, &device, &service, &status)) && status == 0 &&
                SUCCEEDED(pairing2->UnpairAsync(&op)) && SUCCEEDED(rt::await(op, &result)))
            result->get_Status(&unpaired);
        if (unpaired == 0) ++*count;
        if (id) rt::load()->drop(id);
        rt::release(result);
        rt::release(service);
        rt::release(device);
        rt::release(pairing2);
        rt::release(pairing);
        rt::release(info);
    }
    rt::release(list);
    return hr;
}
