# Privacy, minors and terms: checklist for professional review (issue #32)

**Status: draft by the developer, not legal advice.** Everything here must be checked by a
lawyer / privacy professional before Ipazia is offered to anyone outside the family.

## What data Ipazia handles

| Data | Where | Kept | Who sees it |
| --- | --- | --- | --- |
| Student profile (nickname, birth year, school, subjects, notes, preferences) | Tablet (private app storage) | Until changed or app removed | Parent (PIN area). Sent to the proxy with each question **without** real name or birth date (age only). |
| Questions, pictures, answers | Tablet history, encrypted (Android Keystore) | Parent's choice: 30/90/365 days or until deleted; history can be turned off | Student (reopen), parent (search, export, delete) |
| Same, in transit | Ipazia proxy (Cloudflare Workers, EU D1 for metadata) → AI provider | Proxy keeps **no content**, only token counts and cost per tablet | AI provider processes it to answer |
| Device record | Proxy D1 (EU) | Until revoked | Admin (parent) |
| Voice | Android speech service (on-device when available) | Not kept by Ipazia | — |

AI provider: Anthropic API (commercial terms: inputs/outputs are not used for training by
default; retention per Anthropic's commercial data retention policy). A second provider can be
chosen by the admin: it must have equivalent terms.

## Points to verify

### GDPR and Italian law
- [ ] **Age of digital consent in Italy: 14** (art. 2-quinquies Codice privacy). Ipazia targets 14+, but
      setup and consent are done by the parent anyway. Decide whether to also ask the
      student's own acknowledgement at 14+.
- [ ] Legal basis: consent of the parent / student (art. 6(1)(a), art. 8) vs contract.
- [ ] Controller identity (Matteo as individual? a company later?) and contact.
- [ ] Processors: Cloudflare (proxy, EU jurisdiction D1), Anthropic (AI). Data processing
      agreements (DPA) and **transfers outside the EU** (Anthropic is US-based: SCCs / DPF).
- [ ] Records of processing; DPIA likely needed (minors + AI + images of school work that
      may show names or faces).
- [ ] Rights: access, export (history export exists), deletion (delete history, revoke tablet,
      uninstall), objection.
- [ ] Retention periods stated (history default 90 days; proxy usage records: decide, e.g. 13 months).
- [ ] Images may contain third parties' personal data (classmates' names, teacher notes):
      tell users to crop; the preview/crop step exists.

### AI Act (EU)
- [ ] Transparency: users must know they talk to an AI. Done in the chat's opening text and
      in the consent; check wording and placement.
- [ ] Check whether an educational tutor for minors falls into a higher-risk category
      (Annex III covers some education uses such as evaluating learning outcomes; Ipazia
      does not grade, but confirm).

### Anthropic requirements for products serving minors
Source: [Guidelines for organizations serving minors](https://support.claude.com/en/articles/9307344-responsible-use-of-anthropic-s-models-guidelines-for-organizations-serving-minors).

| Requirement | Ipazia today |
| --- | --- |
| Age verification | Parent-managed setup behind a PIN; parent enters the birth year. No independent verification. |
| Content moderation / filtering | System prompt: study topics only, minors' safety rules, crisis numbers (Telefono Azzurro 19696, 112); Claude's own safeguards. No separate filter yet. |
| Monitoring and reporting | Parent can read the history. No reporting channel yet: **to add** (e.g. "report an answer"). |
| Educational resources on safe use | **To write** (short guide for students and parents). |
| Child-safety system prompt from Anthropic | Use it if Anthropic provides one for our use case; ours is in `proxy/src/prompt.ts`. |
| Compliance with child safety / privacy laws | This checklist. |
| Public statement of compliance | **To publish** with the privacy policy. |
| Disclosure that it's an AI | Chat opening text + consent. |

### Google Play (if distributed there)
- [ ] Target audience 14+ ("teen"): content rating questionnaire; Families policy applies only if
      targeting under-13s (not planned).
- [ ] Data safety form (from the table above).
- [ ] Declarations: `SYSTEM_ALERT_WINDOW` (floating button), foreground service types
      `specialUse` and `mediaProjection` (screen capture), with a demo video.
- [ ] Privacy policy URL (public web page).

## Documents
- [Privacy policy draft (Italian)](PRIVACY_POLICY_DRAFT_IT.md)
- Terms of use: to draft after the controller identity is decided.
