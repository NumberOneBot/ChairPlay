// The WinRT interfaces media_panel.cc calls, declared here in their vtable order from the Windows SDK 10.0.19041
// headers (windows.media.h, windows.storage.h, windows.storage.streams.h, systemmediatransportcontrolsinterop.h), which
// zig's MinGW lacks, as ble_abi.h does for Bluetooth's. A slot media_panel.cc never calls keeps its place as unusedN.
#pragma once
#include "ble_abi.h"

namespace media {

#define SLOT(n) virtual HRESULT STDMETHODCALLTYPE unused##n() = 0

struct ISystemMediaTransportControlsInterop : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE GetForWindow(HWND window, REFIID riid, void **controls) = 0;
};
struct IMusicDisplayProperties : IInspectable {
    SLOT(1);
    virtual HRESULT STDMETHODCALLTYPE put_Title(HSTRING value) = 0;
    SLOT(2);
    SLOT(3);
    SLOT(4);
    virtual HRESULT STDMETHODCALLTYPE put_Artist(HSTRING value) = 0;
};
struct IMusicDisplayProperties2 : IInspectable {
    SLOT(1);
    virtual HRESULT STDMETHODCALLTYPE put_AlbumTitle(HSTRING value) = 0;
};
struct IDisplayUpdater : IInspectable {
    SLOT(1);
    virtual HRESULT STDMETHODCALLTYPE put_Type(int value) = 0;
    SLOT(2);
    SLOT(3);
    SLOT(4);
    virtual HRESULT STDMETHODCALLTYPE put_Thumbnail(IInspectable *value) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_MusicProperties(IMusicDisplayProperties **value) = 0;
    SLOT(5);
    SLOT(6);
    SLOT(7);
    virtual HRESULT STDMETHODCALLTYPE ClearAll() = 0;
    virtual HRESULT STDMETHODCALLTYPE Update() = 0;
};
struct ISystemMediaTransportControls : IInspectable {
    SLOT(1);
    virtual HRESULT STDMETHODCALLTYPE put_PlaybackStatus(int value) = 0;
    virtual HRESULT STDMETHODCALLTYPE get_DisplayUpdater(IDisplayUpdater **value) = 0;
    SLOT(2);
    SLOT(3);
    virtual HRESULT STDMETHODCALLTYPE put_IsEnabled(boolean value) = 0;
    SLOT(4);
    virtual HRESULT STDMETHODCALLTYPE put_IsPlayEnabled(boolean value) = 0;
    SLOT(5);
    SLOT(6);
    SLOT(7);
    virtual HRESULT STDMETHODCALLTYPE put_IsPauseEnabled(boolean value) = 0;
    SLOT(8);
    SLOT(9);
    SLOT(10);
    SLOT(11);
    SLOT(12);
    SLOT(13);
    SLOT(14);
    virtual HRESULT STDMETHODCALLTYPE put_IsPreviousEnabled(boolean value) = 0;
    SLOT(15);
    virtual HRESULT STDMETHODCALLTYPE put_IsNextEnabled(boolean value) = 0;
    SLOT(16);
    SLOT(17);
    SLOT(18);
    SLOT(19);
    virtual HRESULT STDMETHODCALLTYPE add_ButtonPressed(ble::IDelegate *handler, ble::EventToken *token) = 0;
    virtual HRESULT STDMETHODCALLTYPE remove_ButtonPressed(ble::EventToken token) = 0;
};
struct IButtonPressedEventArgs : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE get_Button(int *value) = 0;
};
struct IRandomAccessStreamReferenceStatics : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE CreateFromFile(IInspectable *file, IInspectable **reference) = 0;
};
struct IStorageFileStatics : IInspectable {
    virtual HRESULT STDMETHODCALLTYPE GetFileFromPathAsync(HSTRING path, ble::IAsyncOperation **operation) = 0;
};
#undef SLOT

constexpr IID IID_ControlsInterop = {0xddb0472d, 0xc911, 0x4a1f, {0x86, 0xd9, 0xdc, 0x3d, 0x71, 0xa9, 0x5f, 0x5a}};
constexpr IID IID_Controls = {0x99fa3ff4, 0x1742, 0x42a6, {0x90, 0x2e, 0x08, 0x7d, 0x41, 0xf9, 0x65, 0xec}};
constexpr IID IID_MusicDisplayProperties2 = {0x00368462, 0x97d3, 0x44b9, {0xb0, 0x0f, 0x00, 0x8a, 0xfc, 0xef, 0xaf, 0x18}};
constexpr IID IID_StreamReferenceStatics = {0x857309dc, 0x3fbf, 0x4e7d, {0x98, 0x6f, 0xef, 0x3b, 0x1a, 0x07, 0xa9, 0x64}};
constexpr IID IID_StorageFileStatics = {0x5984c710, 0xdaf2, 0x43c8, {0x8b, 0xb4, 0xa4, 0xd3, 0xea, 0xcf, 0xd0, 0x3f}};
// TypedEventHandler<SystemMediaTransportControls, SystemMediaTransportControlsButtonPressedEventArgs>, from the SDK.
constexpr IID IID_ButtonPressedHandler = {0x0557e996, 0x7b23, 0x5bae, {0xaa, 0x81, 0xea, 0x0d, 0x67, 0x11, 0x43, 0xa4}};

} // namespace media
