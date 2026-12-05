// The WinRT interfaces ancs.cc calls, declared here in their vtable order from the Windows SDK 10.0.19041 headers
// (windows.devices.bluetooth*.h, windows.devices.enumeration.h, windows.storage.streams.h, robuffer.h), which zig's
// MinGW lacks, as toast.cc does for the toast's. A slot ancs.cc never calls keeps its place as unusedN.
#pragma once
#include <windows.h>
#include <inspectable.h>

namespace ble {

#define SLOT(n) virtual HRESULT STDMETHODCALLTYPE unused##n() = 0
enum AsyncStatus { STARTED = 0, COMPLETED = 1, CANCELED = 2, ERRORED = 3 };
// EventRegistrationToken (eventtoken.h), which zig's MinGW lacks too.
struct EventToken {
    INT64 value;
};

struct IAsyncInfo : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE get_Id(unsigned *id) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_Status(int *status) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_ErrorCode(HRESULT *code) = 0;
    virtual HRESULT STDMETHODCALLTYPE Cancel() = 0;
    virtual HRESULT STDMETHODCALLTYPE Close() = 0;
};
// IAsyncOperation<T> for any T: its result is a pointer (an interface) or a 32-bit enum.
struct IAsyncOperation : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE put_Completed(void *handler) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_Completed(void **handler) = 0;
    virtual HRESULT STDMETHODCALLTYPE GetResults(void *result) = 0;
};
struct IVectorView : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE GetAt(unsigned index, IInspectable **item) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_Size(unsigned *size) = 0;
};
struct IReferenceByte : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE get_Value(BYTE *value) = 0;
};
// A delegate: IUnknown's three, then Invoke(sender, args).
struct IDelegate : IUnknown {
    virtual HRESULT STDMETHODCALLTYPE Invoke(IInspectable *sender, IInspectable *args) = 0;
};

struct IBuffer : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE get_Capacity(UINT32 *value) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_Length(UINT32 *value) = 0;
    virtual HRESULT STDMETHODCALLTYPE put_Length(UINT32 value) = 0;
};
struct IBufferFactory : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE Create(UINT32 capacity, IBuffer **value) = 0;
};
struct IBufferByteAccess : IUnknown {
    virtual HRESULT STDMETHODCALLTYPE Buffer(BYTE **value) = 0;
};

struct IDeviceInformationStatics2 : IInspectable {
    SLOT(1);
    SLOT(2);
    virtual HRESULT STDMETHODCALLTYPE FindAllAsyncWithKindAqsFilterAndAdditionalProperties(HSTRING aqs, void *properties,
            int kind, IAsyncOperation **operation) = 0;
};
struct IDeviceInformation : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE get_Id(HSTRING *value) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_Name(HSTRING *value) = 0;
};
struct IDeviceInformationPairing;
struct IDeviceInformation2 : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE get_Kind(int *value) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_Pairing(IDeviceInformationPairing **value) = 0;
};
struct IDeviceInformationPairing : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE get_IsPaired(boolean *value) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_CanPair(boolean *value) = 0;
};
struct IDeviceInformationCustomPairing;
struct IDeviceInformationPairing2 : IInspectable {
    SLOT(1);
    virtual HRESULT STDMETHODCALLTYPE get_Custom(IDeviceInformationCustomPairing **value) = 0;
    SLOT(2);
    virtual HRESULT STDMETHODCALLTYPE UnpairAsync(IAsyncOperation **result) = 0;
};
struct IDeviceInformationCustomPairing : IInspectable {
    SLOT(1);
    virtual HRESULT STDMETHODCALLTYPE PairWithProtectionLevelAsync(int kinds, int level, IAsyncOperation **result) = 0;
    SLOT(2);
    virtual HRESULT STDMETHODCALLTYPE add_PairingRequested(IDelegate *handler, EventToken *token) = 0;
    virtual HRESULT STDMETHODCALLTYPE remove_PairingRequested(EventToken token) = 0;
};
struct IDevicePairingRequestedEventArgs : IInspectable {
    SLOT(1);
    SLOT(2);
    SLOT(3);
    virtual HRESULT STDMETHODCALLTYPE Accept() = 0;
};
// IDevicePairingResult and IDeviceUnpairingResult both start with get_Status.
struct IStatusResult : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE get_Status(int *status) = 0;
};

struct IBluetoothLEDevice : IInspectable {
    SLOT(1);
    SLOT(2);
    SLOT(3);
    virtual HRESULT STDMETHODCALLTYPE get_ConnectionStatus(int *value) = 0;
};
struct IBluetoothLEDeviceStatics : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE FromIdAsync(HSTRING id, IAsyncOperation **operation) = 0;
};
struct IBluetoothLEDevice3 : IInspectable {
    SLOT(1);
    SLOT(2);
    SLOT(3);
    SLOT(4);
    SLOT(5);
    virtual HRESULT STDMETHODCALLTYPE GetGattServicesForUuidWithCacheModeAsync(GUID uuid, int cacheMode,
            IAsyncOperation **operation) = 0;
};
struct IBluetoothLEDevice4 : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE get_BluetoothDeviceId(IInspectable **value) = 0;
};
struct IGattSessionStatics : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE FromDeviceIdAsync(IInspectable *deviceId, IAsyncOperation **operation) = 0;
};
struct IGattSession : IInspectable {
    SLOT(1);
    SLOT(2);
    virtual HRESULT STDMETHODCALLTYPE put_MaintainConnection(boolean value) = 0;
};
// IGattDeviceServicesResult, IGattCharacteristicsResult and IGattWriteResult: status, ATT error, then the list.
struct IGattResult : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE get_Status(int *value) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_ProtocolError(IReferenceByte **value) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_Items(IVectorView **value) = 0;
};
struct IGattDeviceService3 : IInspectable {
    SLOT(1);
    SLOT(2);
    SLOT(3);
    SLOT(4);
    SLOT(5);
    SLOT(6);
    SLOT(7);
    SLOT(8);
    virtual HRESULT STDMETHODCALLTYPE GetCharacteristicsForUuidWithCacheModeAsync(GUID uuid, int cacheMode,
            IAsyncOperation **operation) = 0;
};
struct IGattCharacteristic : IInspectable {
    SLOT(1);
    SLOT(2);
    SLOT(3);
    SLOT(4);
    SLOT(5);
    SLOT(6);
    SLOT(7);
    SLOT(8);
    SLOT(9);
    SLOT(10);
    SLOT(11);
    SLOT(12);
    SLOT(13);
    SLOT(14);
    virtual HRESULT STDMETHODCALLTYPE add_ValueChanged(IDelegate *handler, EventToken *token) = 0;
    virtual HRESULT STDMETHODCALLTYPE remove_ValueChanged(EventToken token) = 0;
};
struct IGattCharacteristic3 : IInspectable {
    SLOT(1);
    SLOT(2);
    SLOT(3);
    SLOT(4);
    virtual HRESULT STDMETHODCALLTYPE WriteValueWithResultAsync(IBuffer *value, IAsyncOperation **operation) = 0;
    SLOT(5);
    virtual HRESULT STDMETHODCALLTYPE WriteClientCharacteristicConfigurationDescriptorWithResultAsync(int value,
            IAsyncOperation **operation) = 0;
};
struct IGattValueChangedEventArgs : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE get_CharacteristicValue(IBuffer **value) = 0;
};
#undef SLOT

constexpr IID IID_AsyncInfo = {0x00000036, 0x0000, 0x0000, {0xc0, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x46}};
constexpr IID IID_AgileObject = {0x94ea2b94, 0xe9cc, 0x49e0, {0xc0, 0xff, 0xee, 0x64, 0xca, 0x8f, 0x5b, 0x90}};
constexpr IID IID_BufferFactory = {0x71af914d, 0xc10f, 0x484b, {0xbc, 0x50, 0x14, 0xbc, 0x62, 0x3b, 0x3a, 0x27}};
constexpr IID IID_BufferByteAccess = {0x905a0fef, 0xbc53, 0x11df, {0x8c, 0x49, 0x00, 0x1e, 0x4f, 0xc6, 0x86, 0xda}};
constexpr IID IID_DeviceInformationStatics2 = {0x493b4f34, 0xa84f, 0x45fd, {0x91, 0x67, 0x15, 0xd1, 0xcb, 0x1b, 0xd1, 0xf9}};
constexpr IID IID_DeviceInformation2 = {0xf156a638, 0x7997, 0x48d9, {0xa1, 0x0c, 0x26, 0x9d, 0x46, 0x53, 0x3f, 0x48}};
constexpr IID IID_DeviceInformationPairing2 = {0xf68612fd, 0x0aee, 0x4328, {0x85, 0xcc, 0x1c, 0x74, 0x2b, 0xb1, 0x79, 0x0d}};
constexpr IID IID_BluetoothLEDeviceStatics = {0xc8cf1a19, 0xf0b6, 0x4bf0, {0x86, 0x89, 0x41, 0x30, 0x3d, 0xe2, 0xd9, 0xf4}};
constexpr IID IID_BluetoothLEDevice3 = {0xaee9e493, 0x44ac, 0x40dc, {0xaf, 0x33, 0xb2, 0xc1, 0x3c, 0x01, 0xca, 0x46}};
constexpr IID IID_BluetoothLEDevice4 = {0x2b605031, 0x2248, 0x4b2f, {0xac, 0xf0, 0x7c, 0xee, 0x36, 0xfc, 0x58, 0x70}};
constexpr IID IID_GattSessionStatics = {0x2e65b95c, 0x539f, 0x4db7, {0x82, 0xa8, 0x73, 0xbd, 0xbb, 0xf7, 0x3e, 0xbf}};
constexpr IID IID_GattSession = {0xd23b5143, 0xe04e, 0x4c24, {0x99, 0x9c, 0x9c, 0x25, 0x6f, 0x98, 0x56, 0xb1}};
constexpr IID IID_GattDeviceService3 = {0xb293a950, 0x0c53, 0x437c, {0xa9, 0xb3, 0x5c, 0x32, 0x10, 0xc6, 0xe5, 0x69}};
constexpr IID IID_GattCharacteristic = {0x59cb50c1, 0x5934, 0x4f68, {0xa1, 0x98, 0xeb, 0x86, 0x4f, 0xa4, 0x4e, 0x6b}};
constexpr IID IID_GattCharacteristic3 = {0x3f3c663e, 0x93d4, 0x406b, {0xb8, 0x17, 0xdb, 0x81, 0xf8, 0xed, 0x53, 0xb3}};
// TypedEventHandler<GattCharacteristic, GattValueChangedEventArgs> and <DeviceInformationCustomPairing,
// DevicePairingRequestedEventArgs>, as the SDK's headers give them.
constexpr IID IID_ValueChangedHandler = {0xc1f420f6, 0x6292, 0x5760, {0xa2, 0xc9, 0x9d, 0xdf, 0x98, 0x68, 0x3c, 0xfc}};
constexpr IID IID_PairingRequestedHandler = {0xfa65231f, 0x4178, 0x5de1, {0xb2, 0xcc, 0x03, 0xe2, 0x2d, 0x77, 0x02, 0xb4}};

} // namespace ble
