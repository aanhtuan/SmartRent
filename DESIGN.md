# SmartRent internal interface

Established implementation: `frontend/tailwind.config.js`, `frontend/src/index.css`,
shared UI components and the internal workflow screens. Product authority is
[PRODUCT.md](PRODUCT.md) and [internal requirements](docs/internal-requirements.md).
Desktop landlord work is primary; phone and tablet retain the same tasks.

- Typography: Be Vietnam Pro with existing sans fallbacks. Body and form fields
  use readable sizes; headings use a fixed rem scale. Currency, meters and table
  values use tabular numerals and right alignment.
- Palette: primary `#26766D`, hover `#1C625A`, soft `#DDEFE9`; ink `#243431`,
  secondary `#52645E`, muted `#65756F`; background `#F7F9F7`, white surfaces,
  subtle `#F0F4F2`, border `#E5ECE8`. Status colors communicate business state.
- Controls: shared Input/Select/Textarea/Button, visible labels, 44px normal
  controls, visible focus ring. Control/card/panel radii are 8/12/16px.
- Layout: desktop side navigation follows setup → occupancy → monthly billing →
  follow-up. Mobile navigation collapses behind an explicitly labeled menu.
  Data tables scroll inside their region; invoice lists switch to phone rows.
- Dialogs: portal above the app, bounded viewport height, internal scrolling,
  initial focus, Tab containment, Escape close and focus return to the opener.
- State: show loading, actionable empty states and recoverable errors. Preserve
  user input on failed writes. Successful receipts clear allocations; retrying
  an unchanged failed receipt preserves its submission key.
- Financial wording: distinguish draft, issued invoice, payment information
  awaiting review and money actually received. Proof alone never reduces debt.
- Motion: short state transitions; honor reduced motion. No decorative animation
  is required for operational tasks.

Verification captures live in ignored `.local/design-after/`; synthetic fixture
screens are distinguished from the real empty local backend in the execution report.
