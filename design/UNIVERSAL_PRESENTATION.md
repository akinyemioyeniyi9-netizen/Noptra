# Universal presentation workspace 0.5

Product headline: **Your world, in view.** Supporting copy: Media, documents and presentations.

The grouped entry architecture separates content types (Media, Documents, Online) from locations (native system file picker and installed cloud providers). The original transparent Filament launcher is retained. Compact brand lockup, spring press feedback, grouped sheets, recent content, and fixed navigation replace the oversized hero and tile grid. Device checks and observations remain in Advanced diagnostics; no research copy in ordinary navigation.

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
