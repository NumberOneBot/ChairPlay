// Pairing the iPhone over Bluetooth LE, which ANCS needs: Windows Settings pairs it over classic Bluetooth only, with no
// LE key. Found live (2026-12-05): the iPhone takes LE pairing only as Just Works and only with no pairing to this PC
// left on either side; the LE pairing then makes the classic one too, which CarPlay's Bluetooth start uses.
#include "winrt_rt.h"

namespace {

constexpr int CONFIRM_ONLY = 1, ENCRYPTION = 2;

// Whether [info]'s name holds [hint], letter case aside.
bool named(IInspectable *info, const wchar_t *hint) {
    HSTRING name = nullptr;
    if (FAILED(reinterpret_cast<ble::IDeviceInformation *>(info)->get_Name(&name)) || !name) return false;
    wchar_t lower[256] = {}, wanted[256] = {};
    lstrcpynW(lower, rt::load()->chars(name, nullptr), 256);
    lstrcpynW(wanted, hint, 256);
    rt::load()->drop(name);
    CharLowerW(lower);
    CharLowerW(wanted);
    return wcsstr(lower, wanted) != nullptr;
}

// Calls [each] with every association endpoint (LE, then classic when [classic]) whose name holds [hint], and its
// pairing's two interfaces.
template <typename F> HRESULT forEach(const wchar_t *hint, bool classic, F each) {
    HRESULT hr = S_OK;
    for (bool lowEnergy : {true, false}) {
        if (!lowEnergy && !classic) break;
        ble::IVectorView *list = nullptr;
        unsigned size = 0;
        hr = rt::endpoints(lowEnergy, &list);
        if (SUCCEEDED(hr)) list->get_Size(&size);
        for (unsigned i = 0; SUCCEEDED(hr) && i < size; i++) {
            IInspectable *info = nullptr;
            ble::IDeviceInformationPairing *pairing = nullptr;
            ble::IDeviceInformationPairing2 *pairing2 = nullptr;
            if (SUCCEEDED(list->GetAt(i, &info)) && named(info, hint) && SUCCEEDED(rt::pairingOf(info, &pairing, &pairing2)))
                hr = each(pairing, pairing2);
            rt::release(pairing2);
            rt::release(pairing);
            rt::release(info);
        }
        rt::release(list);
    }
    return hr;
}

} // namespace

// Pairs the one unpaired LE device named like [hint] as Just Works, accepting on the PC's side; the iPhone asks its
// user. [status] is Windows' DevicePairingResultStatus (0 paired), -1 when no such device can pair, -2 when several
// can: any device may take the name, so with two nearby neither is paired. A negative HRESULT for a Windows failure.
extern "C" __declspec(dllexport) int cpw_le_pair(const wchar_t *hint, int *status) {
    *status = -1;
    if (!rt::load()) return E_NOINTERFACE;
    auto candidate = [](ble::IDeviceInformationPairing *pairing) {
        boolean paired = true, canPair = false;
        pairing->get_IsPaired(&paired);
        pairing->get_CanPair(&canPair);
        return !paired && canPair;
    };
    int candidates = 0;
    HRESULT counted = forEach(hint, false, [&](ble::IDeviceInformationPairing *pairing, ble::IDeviceInformationPairing2 *) {
        if (candidate(pairing)) candidates++;
        return S_OK;
    });
    if (FAILED(counted) || candidates != 1) {
        if (candidates > 1) *status = -2;
        return counted;
    }
    bool tried = false;
    return forEach(hint, false, [&](ble::IDeviceInformationPairing *pairing, ble::IDeviceInformationPairing2 *pairing2) {
        if (tried || !candidate(pairing)) return S_OK;
        tried = true;
        ble::IDeviceInformationCustomPairing *custom = nullptr;
        ble::IAsyncOperation *op = nullptr;
        ble::IStatusResult *result = nullptr;
        ble::EventToken token{};
        auto *accept = rt::handler(ble::IID_PairingRequestedHandler, [](IInspectable *, IInspectable *args) {
            reinterpret_cast<ble::IDevicePairingRequestedEventArgs *>(args)->Accept();
        });
        HRESULT hr = pairing2->get_Custom(&custom);
        if (SUCCEEDED(hr)) hr = custom->add_PairingRequested(accept, &token);
        if (SUCCEEDED(hr)) hr = custom->PairWithProtectionLevelAsync(CONFIRM_ONLY, ENCRYPTION, &op);
        // The iPhone's prompt waits for its user.
        if (SUCCEEDED(hr)) hr = rt::await(op, &result, 90000);
        if (SUCCEEDED(hr)) result->get_Status(status);
        if (custom) custom->remove_PairingRequested(token);
        accept->Release();
        rt::release(result);
        rt::release(custom);
        return hr;
    });
}

// Unpairs every paired device, LE and classic, named like [hint]; [count] how many went.
extern "C" __declspec(dllexport) int cpw_bt_unpair(const wchar_t *hint, int *count) {
    *count = 0;
    if (!rt::load()) return E_NOINTERFACE;
    return forEach(hint, true, [&](ble::IDeviceInformationPairing *pairing, ble::IDeviceInformationPairing2 *pairing2) {
        boolean paired = false;
        pairing->get_IsPaired(&paired);
        if (!paired) return S_OK;
        ble::IAsyncOperation *op = nullptr;
        ble::IStatusResult *result = nullptr;
        int status = -1;
        HRESULT hr = pairing2->UnpairAsync(&op);
        if (SUCCEEDED(hr)) hr = rt::await(op, &result);
        if (SUCCEEDED(hr)) result->get_Status(&status);
        rt::release(result);
        if (status == 0) ++*count;
        return hr;
    });
}
