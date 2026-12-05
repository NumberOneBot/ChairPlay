// The WinRT runtime as ancs.cc and le_pairing.cc use it: combase.dll's functions, loaded once at run time (zig's MinGW
// has no import library for them), strings, waiting on an async operation, and a delegate object for an event.
#pragma once
#include "ble_abi.h"
#include <roapi.h>
#include <winstring.h>
#include <initializer_list>

namespace rt {

struct Functions {
    HRESULT(WINAPI *init)(RO_INIT_TYPE) = nullptr;
    HRESULT(WINAPI *activate)(HSTRING, IInspectable **) = nullptr;
    HRESULT(WINAPI *factory)(HSTRING, REFIID, void **) = nullptr;
    HRESULT(WINAPI *create)(PCWSTR, UINT32, HSTRING *) = nullptr;
    HRESULT(WINAPI *drop)(HSTRING) = nullptr;
    PCWSTR(WINAPI *chars)(HSTRING, UINT32 *) = nullptr;
};

// combase's functions, or null when Windows lacks them; the calling thread joins the multithreaded apartment, once.
inline const Functions *load() {
    static Functions fns = [] {
        Functions f;
        HMODULE combase = LoadLibraryW(L"combase.dll");
        if (!combase) return f;
        f.init = reinterpret_cast<decltype(f.init)>(GetProcAddress(combase, "RoInitialize"));
        f.activate = reinterpret_cast<decltype(f.activate)>(GetProcAddress(combase, "RoActivateInstance"));
        f.factory = reinterpret_cast<decltype(f.factory)>(GetProcAddress(combase, "RoGetActivationFactory"));
        f.create = reinterpret_cast<decltype(f.create)>(GetProcAddress(combase, "WindowsCreateString"));
        f.drop = reinterpret_cast<decltype(f.drop)>(GetProcAddress(combase, "WindowsDeleteString"));
        f.chars = reinterpret_cast<decltype(f.chars)>(GetProcAddress(combase, "WindowsGetStringRawBuffer"));
        return f;
    }();
    if (!fns.init || !fns.activate || !fns.factory || !fns.create || !fns.drop || !fns.chars) return nullptr;
    static thread_local bool joined = false;
    if (!joined) joined = SUCCEEDED(fns.init(RO_INIT_MULTITHREADED)) || true;
    return &fns;
}

// An HSTRING owned for the scope.
struct Str {
    HSTRING value = nullptr;
    explicit Str(const wchar_t *text) { load()->create(text, static_cast<UINT32>(lstrlenW(text)), &value); }
    ~Str() { if (value) load()->drop(value); }
};

template <typename T> void release(T *&p) {
    if (p) p->Release();
    p = nullptr;
}

template <typename T> HRESULT factory(const wchar_t *runtimeClass, REFIID iid, T **out) {
    Str name(runtimeClass);
    return load()->factory(name.value, iid, reinterpret_cast<void **>(out));
}

// [op]'s result into [result] once it completes, polled, as none of its callers has a thread to spare for it;
// cancelled after [millis]. Releases [op].
inline HRESULT await(ble::IAsyncOperation *op, void *result, DWORD millis = 30000) {
    if (!op) return E_POINTER;
    ble::IAsyncInfo *info = nullptr;
    HRESULT hr = op->QueryInterface(ble::IID_AsyncInfo, reinterpret_cast<void **>(&info));
    int status = ble::STARTED;
    for (DWORD waited = 0; SUCCEEDED(hr); waited += 10) {
        hr = info->get_Status(&status);
        if (FAILED(hr) || status != ble::STARTED) break;
        if (waited >= millis) {
            info->Cancel();
            hr = HRESULT_FROM_WIN32(ERROR_TIMEOUT);
            break;
        }
        Sleep(10);
    }
    if (SUCCEEDED(hr) && status == ble::ERRORED) info->get_ErrorCode(&hr);
    else if (SUCCEEDED(hr) && status == ble::CANCELED) hr = E_ABORT;
    else if (SUCCEEDED(hr)) hr = op->GetResults(result);
    release(info);
    op->Release();
    return hr;
}

constexpr IID IID_Unknown = {0x00000000, 0x0000, 0x0000, {0xc0, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x46}};

// An event's delegate, [iid] the event's TypedEventHandler, [on] called with its sender and args; agile, so Windows
// calls it on its own threads.
template <typename F> struct Handler : ble::IDelegate {
    LONG refs = 1;
    IID iid;
    F on;
    Handler(const IID &i, F f) : iid(i), on(f) {}
    HRESULT STDMETHODCALLTYPE QueryInterface(REFIID riid, void **out) override {
        if (IsEqualIID(riid, IID_Unknown) || IsEqualIID(riid, iid) || IsEqualIID(riid, ble::IID_AgileObject)) {
            *out = this;
            AddRef();
            return S_OK;
        }
        *out = nullptr;
        return E_NOINTERFACE;
    }
    ULONG STDMETHODCALLTYPE AddRef() override { return InterlockedIncrement(&refs); }
    ULONG STDMETHODCALLTYPE Release() override {
        LONG left = InterlockedDecrement(&refs);
        if (left == 0) delete this;
        return left;
    }
    HRESULT STDMETHODCALLTYPE Invoke(IInspectable *sender, IInspectable *args) override {
        on(sender, args);
        return S_OK;
    }
};
template <typename F> Handler<F> *handler(const IID &iid, F f) { return new Handler<F>(iid, f); }

// The association endpoints (paired or seen) of Bluetooth LE or classic, their DeviceInformation list.
inline HRESULT endpoints(bool lowEnergy, ble::IVectorView **out) {
    ble::IDeviceInformationStatics2 *statics = nullptr;
    HRESULT hr = factory(L"Windows.Devices.Enumeration.DeviceInformation", ble::IID_DeviceInformationStatics2, &statics);
    Str aqs(lowEnergy ? L"System.Devices.Aep.ProtocolId:=\"{bb7bb05e-5972-42b5-94fc-76eaa7084d49}\""
                      : L"System.Devices.Aep.ProtocolId:=\"{e0cbf06c-cd8b-4647-bb8a-263b43f0f974}\"");
    ble::IAsyncOperation *op = nullptr;
    constexpr int ASSOCIATION_ENDPOINT = 5;
    if (SUCCEEDED(hr)) hr = statics->FindAllAsyncWithKindAqsFilterAndAdditionalProperties(aqs.value, nullptr, ASSOCIATION_ENDPOINT, &op);
    if (SUCCEEDED(hr)) hr = await(op, out);
    release(statics);
    return hr;
}

// [info]'s pairing, both of its interfaces.
inline HRESULT pairingOf(IInspectable *info, ble::IDeviceInformationPairing **pairing, ble::IDeviceInformationPairing2 **pairing2) {
    ble::IDeviceInformation2 *info2 = nullptr;
    HRESULT hr = info->QueryInterface(ble::IID_DeviceInformation2, reinterpret_cast<void **>(&info2));
    if (SUCCEEDED(hr)) hr = info2->get_Pairing(pairing);
    if (SUCCEEDED(hr)) hr = (*pairing)->QueryInterface(ble::IID_DeviceInformationPairing2, reinterpret_cast<void **>(pairing2));
    release(info2);
    return hr;
}

} // namespace rt
