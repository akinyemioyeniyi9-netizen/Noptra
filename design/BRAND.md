# SKIME | Prism Aperture V3
Beyond the screen. Supersedes the initial Light Path identity. Six swept prismatic blades surround a luminous aperture; ice and amber facets suggest the spectrum. An abstract optical instrument metaphor, not a physical output claim. Name, mark and tagline are not commercially cleared.
## Visual system
Midnight #070D19, Slate #142135, Glacial #75DFFF, Ember #FFC57D, Porcelain #F3F7FC, Ink #102139. Appearance-specific contrast tokens in tokens.json. Gradients for ornament and edges, not body-text backgrounds. SF and Roboto; light Ski and heavy me wordmark; display 34, title 22, body 16, caption 13; system-scaled. Rounded 24-point elevated glass panels, generous spacing, hairline borders, native 44pt/48dp touch targets.
Canonical six polygons and centre diamond on 100-unit grid; minimum 32px, clear space 10 units. Full-colour, light, monochrome and app-icon variants. No static rotation/distortion or placement over noisy backgrounds. No decorative graphic presented as measurement data.
## Motion and depth
Matching static OS launch and 2.6s cinematic in-app reveal: perspective particle field, six staggered rotating blades, aperture focus, halo bloom, wordmark rise, fade into laboratory. Immediate Skip. Hero has layered ring geometry with perspective projection, drag tilt and spring return. Navigation uses bounded fade/scale transitions. Glows and particle drift are slow, bounded and decorative; never flash. Suppress all decorative motion for reduced-motion settings or while an optical experiment is active. Safety state, start and stop stay immediate, independent of effects.
## Workspace
Laboratory: immersive instrument hero, live command status, separately grouped control and observation panels. Records: local research journal with clear empty state and share/delete. About: brand story and honest capability boundary. Native navigation, accessible labels and scalable content. Actual device rendering and accessibility are to be verified separately.

## Sonic identity and rebrand compatibility
Original 2.35-second stereo optical signature, 44.1 kHz, MP3 192 kb/s, generated without third-party samples. The signature is optional and off by default. It follows the cold-launch visual reveal, never loops, skips preview and reduced-motion paths, respects silent mode, and stops when skipped or inactive. Auditory quality and device playback require physical verification. Skime is the selected working name, inspired by the Scots word skime (a gleam or flash of light), subject to formal clearance. Application identifiers, namespaces, and observation and preference keys use the Skime identity. Earlier research installations are separate applications and their local records are not automatically transferred. The existing Prism Aperture geometry remains pending visual acceptance.

The solid aperture facets now assemble in three dimensions using the shared GLB animation timeline; native vector fallback remains available without decorative GPU effects. The assembled pose is shared across launch and workspace. Physical device and actual runtime visual acceptance remain outstanding.

## Consumer product evolution (0.4)
Projector / Library / Settings supersede the initial laboratory workspace. Launch presents the Skime wordmark and Beyond the screen only. Research activity is internal; optional device checks are labeled accurately and kept separate. No image-forming hardware has yet been established.

## Shared layout tokens
Spacing, corner radius, touch-target and type-scale values live in design/tokens.json under `layout`. design/generate_tokens.py generates SkimeTokens.swift and SkimeTokens.kt from them, and design/check_design.py fails CI if either file is stale. Use these tokens, not literals, for card (20), control (14) and sheet (28) radii.
