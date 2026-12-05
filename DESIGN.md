# SmartRent internal interface

Established implementation: `frontend/tailwind.config.js`, `frontend/src/index.css`,
shared UI components and the internal workflow screens. Product authority is
[PRODUCT.md](PRODUCT.md) and [internal requirements](docs/internal-requirements.md).
Desktop landlord work is primary; phone and tablet retain the same tasks.

- Typography: Be Vietnam Pro with existing sans fallbacks. Body and form fields
  use readable sizes; headings use a fixed rem scale. Currency, meters and table
  values use tabular numerals and right alignment.
- Palette: owner-selected “Hồng sen nhẹ” reference screenshot (05/12/2026),
  superseding the lighter action treatment from the MoMo Partners palette.
  Primary `#A50064`, hover `#870052`, pressed `#700044`, white action text.
  Selection `#FFF0F7`, canvas `#FCFAFB`, white cards/sidebar/header, subtle
  `#F8F4F6`, border `#EADDE5`. Ink `#251B23`, secondary `#655760`, muted
  `#75656F`. Pink is sparse: actions, links, wordmark, active navigation and AI
  panel headings. Body text, amounts and generated AI text stay dark.
  Action aliases keep solid backgrounds and foregrounds paired across screens.
- Status palette follows the reference: success `#18794E` on `#EAF7EF`, warning
  `#9A5B00` on `#FFF4D6`, error `#C62828` on `#FDECEC`, information `#1D5FD2`
  on `#EDF3FF`. Always pair color with labels/icons. Invoice categories retain
  MoMo pink `#A50064`, orange `#E24F2D`, blue `#1C66BB`, purple `#7759D2`,
  with labels, amounts and percentages for interpretation. The source reference
  is https://momopartners.m-n.associates/mau-sac/bang-mau-momo/; the owner’s
  selected screenshot defines the final theme rather than exact brand replication.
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
