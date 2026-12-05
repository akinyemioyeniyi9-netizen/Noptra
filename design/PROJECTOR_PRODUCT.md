# Skime product architecture 0.4

## User-facing application
Projector, Library and Settings. Photo and video files are copied into private local storage (250 MB maximum per item); no account or upload. iOS PhotosPicker and Files, Android document picker. Local media is previewed using native image decoding and AVPlayer/VideoView. YouTube links are validated, canonicalized and opened through the official website or installed player on explicit user action; no scraping, downloading or implied offline playback. Device checks and previous observation records remain available in Settings; existing torch safety policy remains intact.

## Physical projection feasibility
Target: 14-inch diagonal, 16:9, 5–50 cm distance (Product Owner mandate; 20–50 cm is the practical sub-range), dark room, no added optics or hardware. For diagonal D=35.56 cm, width D*16/sqrt(337) ≈ 31.0 cm and height D*9/sqrt(337) ≈ 17.4 cm. Required horizontal field of view is 2 atan(width/(2 distance)), approximately 144.2° at 5 cm, 75.5° at 20 cm and 34.4° at 50 cm. These are geometric requirements, not measured performance.

A fixed torch with one scalar brightness command and fixed optics produces I(x,y,t)=a(t)P(x,y), ignoring ambient light and nonlinearities. Under that model temporal averaging cannot supply independently addressable image pixels. The synthetic rank test verifies this limited model, not a proof about every potential future device architecture. Existing public torch APIs expose strength but not spatial modulation; no verified image-forming output is available on the tested platform. A real physical projection implementation requires a documented controllable spatial light modulator or other validated optical mechanism. No simulation, external screen playback or steady torch is described as wall projection. Start projection (labelled "Send to screen" with a connected display, "Begin lens projection" in Lens mode) is a separate explicit action that unlocks only after a successful preview and presents that item through the chosen mode; it never claims the phone itself projects; no unsafe experimentation or hardware modification.

## Rendering and layout
Retain Filament 1.81.0 and original GLB animation. Use transparent swapchain, transparent clear color and translucent View blend mode; native surfaces are non-opaque. iOS uses fixed non-overlapping header and tab bar; Android Scaffold owns insets. GPU and audio quality require physical-device re-testing. Hosted captures are portable fallback, not proof of device GPU composition.

## Evidence
Automated numerical, link-validation, geometry, brand, safety and native build checks; runtime screen captures. Actual media picker flows, video formats, persistence, launch sound and compositing require physical-device testing. No production or physical projection claim.

## Projection modes (0.7)
Screen (this phone or a connected screen), Lens (pre-mirrored and flipped content for a phone behind a user-supplied magnifier at 10 to 50 cm; the Mandate currently forbids external optical attachments, so this needs a recorded Product Owner decision) and Plain wall (bright content on a black surround for a wall or pico projector). Corrections: mirror, flip, keystone (+-30), margin. A test pattern supports alignment. External displays are used through system mirroring (HDMI/USB-C, Cast, AirPlay); the app detects them and offers the platform's connection UI. Presenter tools: timer, blackout, pointer. Physical image formation by the phone itself remains unavailable.
