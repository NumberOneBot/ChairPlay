// The CarPlay window in Windows' media panel (System Media Transport Controls, through its interop for a desktop
// window): the iPhone's track, artist, album, and cover while a session plays, and the panel's previous, play, pause,
// and next buttons handed to a callback.
#include "media_abi.h"
#include "winrt_rt.h"

namespace {

using Pressed = void (*)(int button);

constexpr int CLOSED = 0, PLAYING = 3, PAUSED = 4, MUSIC = 1;

struct Panel {
    media::ISystemMediaTransportControls *controls = nullptr;
    ble::EventToken token{};
};

// A StorageFile's stream reference for the image at [path], which the panel shows as the cover.
HRESULT coverAt(const wchar_t *path, IInspectable **reference) {
    media::IStorageFileStatics *files = nullptr;
    media::IRandomAccessStreamReferenceStatics *references = nullptr;
    ble::IAsyncOperation *op = nullptr;
    IInspectable *file = nullptr;
    rt::Str where(path);
    HRESULT hr = rt::factory(L"Windows.Storage.StorageFile", media::IID_StorageFileStatics, &files);
    if (SUCCEEDED(hr)) hr = files->GetFileFromPathAsync(where.value, &op);
    if (SUCCEEDED(hr)) hr = rt::await(op, &file, 5000);
    if (SUCCEEDED(hr)) hr = rt::factory(L"Windows.Storage.Streams.RandomAccessStreamReference", media::IID_StreamReferenceStatics, &references);
    if (SUCCEEDED(hr)) hr = references->CreateFromFile(file, reference);
    rt::release(references);
    rt::release(file);
    rt::release(files);
    return hr;
}

} // namespace

// Opens the panel for the window [hwnd]; [pressed] gets Windows' SystemMediaTransportControlsButton (Play 0, Pause 1,
// Next 6, Previous 7). A negative HRESULT for a Windows failure.
extern "C" __declspec(dllexport) int cpw_media_open(HWND hwnd, Pressed pressed, void **handle) {
    *handle = nullptr;
    if (!rt::load()) return E_NOINTERFACE;
    auto *panel = new Panel();
    media::ISystemMediaTransportControlsInterop *interop = nullptr;
    HRESULT hr = rt::factory(L"Windows.Media.SystemMediaTransportControls", media::IID_ControlsInterop, &interop);
    if (SUCCEEDED(hr)) hr = interop->GetForWindow(hwnd, media::IID_Controls, reinterpret_cast<void **>(&panel->controls));
    rt::release(interop);
    auto *on = rt::handler(media::IID_ButtonPressedHandler, [pressed](IInspectable *, IInspectable *args) {
        int button = -1;
        if (SUCCEEDED(reinterpret_cast<media::IButtonPressedEventArgs *>(args)->get_Button(&button))) pressed(button);
    });
    if (SUCCEEDED(hr)) hr = panel->controls->add_ButtonPressed(on, &panel->token);
    on->Release();
    for (auto put : {&media::ISystemMediaTransportControls::put_IsPlayEnabled, &media::ISystemMediaTransportControls::put_IsPauseEnabled,
                     &media::ISystemMediaTransportControls::put_IsNextEnabled, &media::ISystemMediaTransportControls::put_IsPreviousEnabled})
        if (SUCCEEDED(hr)) hr = (panel->controls->*put)(true);
    if (FAILED(hr)) {
        rt::release(panel->controls);
        delete panel;
        return hr;
    }
    *handle = panel;
    return S_OK;
}

// Shows [title], [artist], and [album], playing or paused, with the image at [cover] (null keeps none).
extern "C" __declspec(dllexport) int cpw_media_update(void *handle, const wchar_t *title, const wchar_t *artist,
        const wchar_t *album, int playing, const wchar_t *cover) {
    auto *panel = static_cast<Panel *>(handle);
    if (!panel || !rt::load()) return E_POINTER;
    media::IDisplayUpdater *updater = nullptr;
    media::IMusicDisplayProperties *music = nullptr;
    media::IMusicDisplayProperties2 *music2 = nullptr;
    IInspectable *image = nullptr;
    rt::Str titleText(title), artistText(artist), albumText(album);
    HRESULT hr = panel->controls->put_IsEnabled(true);
    if (SUCCEEDED(hr)) hr = panel->controls->put_PlaybackStatus(playing ? PLAYING : PAUSED);
    if (SUCCEEDED(hr)) hr = panel->controls->get_DisplayUpdater(&updater);
    if (SUCCEEDED(hr)) hr = updater->ClearAll();
    if (SUCCEEDED(hr)) hr = updater->put_Type(MUSIC);
    if (SUCCEEDED(hr)) hr = updater->get_MusicProperties(&music);
    if (SUCCEEDED(hr)) hr = music->put_Title(titleText.value);
    if (SUCCEEDED(hr)) hr = music->put_Artist(artistText.value);
    if (SUCCEEDED(hr) && SUCCEEDED(music->QueryInterface(media::IID_MusicDisplayProperties2, reinterpret_cast<void **>(&music2))))
        music2->put_AlbumTitle(albumText.value);
    // A cover Windows cannot read leaves the panel without one, not without the track.
    if (SUCCEEDED(hr) && cover && SUCCEEDED(coverAt(cover, &image))) updater->put_Thumbnail(image);
    if (SUCCEEDED(hr)) hr = updater->Update();
    rt::release(image);
    rt::release(music2);
    rt::release(music);
    rt::release(updater);
    return hr;
}

// Takes the window out of the panel: no session plays.
extern "C" __declspec(dllexport) int cpw_media_clear(void *handle) {
    auto *panel = static_cast<Panel *>(handle);
    if (!panel || !rt::load()) return E_POINTER;
    media::IDisplayUpdater *updater = nullptr;
    HRESULT hr = panel->controls->get_DisplayUpdater(&updater);
    if (SUCCEEDED(hr)) hr = updater->ClearAll();
    rt::release(updater);
    panel->controls->put_PlaybackStatus(CLOSED);
    panel->controls->put_IsEnabled(false);
    return hr;
}
