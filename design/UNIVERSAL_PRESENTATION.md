# Universal presentation workspace 0.5

Product headline: **Up next** Supporting copy: Media, documents and presentations.

The grouped entry architecture separates content types (Media, Documents, Online) from locations (native system file picker and installed cloud providers). The original transparent Filament launcher is retained. Compact brand lockup, spring press feedback, grouped sheets, recent content, and fixed navigation replace the oversized hero and tile grid. Device checks and observations remain in Advanced diagnostics; no research copy in ordinary navigation.

## Queue ordering and manual overrides

New imports insert immediately after the last queued item of the matching group. Images group together regardless of extension; audio and video each form their own group. Documents use exact case-insensitive extensions (PDF with PDF, DOCX with DOCX, DOC separate from DOCX, PPT separate from PPTX, etc.). YouTube links form a separate online group. A newly encountered group is appended. Within a group, new imports retain successful import order; an existing manual order is not globally sorted or reset on import or relaunch. Users can move individual items across groups, remove them with confirmation, and select any item. Importing does not interrupt the currently selected item or automatically enable playback. Queue order is distinct from user-controlled automatic advancement, timing, repeat and shuffle.

Both native policy tests cover interleaved imports, case-insensitive document extension matching, distinct legacy/modern document extensions, empty queues, new groups and manually split groups. Native runtime validation of import persistence and controls remains required.

## Manual preview and next presentation

Tap any queued item, including a different media category or document extension, to select its preview immediately and bring the preview into view. Supported local audio/video prepare for playback as soon as selected, without forced autoplay. An inline selection choice offers exactly Preview and Cancel. The preview loads immediately; Preview accepts the selected preview and dismisses the choice. Cancel restores the preceding selection and leaves the prior confirmed override intact. A separate Present next action appears after selection acceptance, enabled only after successful local preview/decoder readiness (or explicit review of a supported system document preview). This action explicitly schedules the next presentation; no additional confirmation prompt is required. Presentation cannot start while a selection choice is pending. Preview readiness is session-local and invalidated by removal. Full-screen presentation and automatic advancement both enforce the preview gate; automatic progression prepares the next same-group preview in place and resumes only on successful readiness; failures, unsupported previews, backgrounding and a 30-second readiness timeout stop presentation. Manual file navigation opens the Preview/Cancel selection. External-only YouTube and unsupported files cannot satisfy the native preview gate. Confirming does not alter persisted queue order. The confirmation can be cleared or replaced; removing a scheduled item invalidates it. Full-screen on-device presentation starts from the confirmed target (otherwise the current presentation cursor or the first saved queue item), consumes that override, and continues in queue order subject to user preferences. Choose next exits the current full-screen on-device presentation to permit selection and preview. Up/down remain available within and across groups. A confirmation is not permission to activate optical emission. Physical wall projection remains unavailable.

## Continuous playback policy (consolidated)
Automatic advancement is opt-in and remains inside the current media category or exact document extension, respecting the saved relative group order. Repeat One repeats the item; Repeat All repeats only that group; Shuffle selects unplayed members of the group before repeating. Manual navigation can cross groups and uses the preview-first workflow. Each automatically selected item is prepared with the new local renderer/player before continuous playback resumes; no repeated manual approval. Manual-mode static items do not start a slideshow. Unsupported files stop rather than skip into unrelated content. Quick Look requires prior user review because its readiness cannot be established by the public preview API; external YouTube links do not qualify as local previews. Physical projection remains disabled. Native runtime, timing, rendering and failure-path tests are outstanding.

## Document support, not a fidelity guarantee
Both platforms import PDF, PPT/PPTX/PPS/PPSX, DOC/DOCX, XLS/XLSX, CSV, ODT/ODP/ODS, TXT/RTF/MD into a private local library. Native file providers determine available sources; Skime has no dedicated cloud account integration. Per-file import limit 250 MB. No macros or scripts execute.

| Format | iOS | Android |
|---|---|---|
| PDF | PDFKit page navigation, rotation, zoom via PDFView, auto advance | PdfRenderer pages, rotation, zoom and auto advance |
| Office and ODF | Quick Look when system declares preview support; otherwise share/open | Bounded text extraction for OOXML and ODF; installed viewer for original layout and legacy formats |
| TXT/CSV/MD | bounded UTF-8 text | bounded UTF-8 text |
| Legacy Office/RTF | conditional Quick Look | compatible installed app required |

Android text extraction is not a layout renderer: presentation text is ordered by slide part number, not a promise of fidelity to the original deck sequence; spreadsheet extraction does not evaluate formulas or resolve all shared-string references. Embedded assets, fonts, transitions, encryption and complex layout are not guaranteed. Android ZIP preview bounds entries, individual expansion and aggregate size; XML external entities and DTDs are rejected. The original remains available to a compatible viewer only on explicit user action via scoped file URI. Native import and external viewer behavior require device testing. No paid SDK, document upload or new network service.

Full-screen presentation is on-device only. Physical projection remains unavailable because no image-forming optical mechanism has been verified. Existing safety and capability boundary retained. Geometry and scalar illumination feasibility tests retained. No claim of a genuine wall projector.

## Verification
Native builds, policy tests, synthetic document fixtures, brand regression, existing optical tests and hosted screenshot checks. Physical-device file picker, PDF gestures, Office fidelity, large-text layouts, 3D and audio require separate validation.
