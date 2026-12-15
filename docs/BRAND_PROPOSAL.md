# Name, brand and icon: proposal (issue #33)

## Name: Ipazia (decided 2026-12-15)
Matteo chose **Ipazia**, after Hypatia of Alexandria, mathematician, astronomer and teacher.
"Nudge" was dropped because many apps already use it, including education apps
("Nudge Learning", "Nudge Education").

Checks done on 2026-12-15 (store search only):
- No app named "Ipazia" on Google Play or the App Store. The University of Florence runs a
  web platform called Ipazia (ipazia.unifi.it), which is not an app.
- The English form "Hypatia" is taken by an AI maths app, so the name stays Italian.

Still to do before a public launch:
- [ ] Search the EUIPO (TMview) and UIBM trademark databases, classes 9 (software) and 41 (education).
- [ ] Check a domain and a Play Store developer name.

What changed with the rename: only the names people see (app name, screens, tutor prompt,
admin page, docs). Internal names stay `nudge` on purpose: the package `app.nudge.tutor`
(changing it would make Android treat it as a different app, losing history and pairing),
the proxy worker `nudge-proxy` and its URL, the D1 database, GitHub secret names, the
`nudge://pair` link and the repository name. Revisit the package name before the first
Play Store upload, when a fresh install does not matter.

## Visual identity
- **Idea**: a speech bubble with a small arrow pushing forward: help in conversation,
  one step at a time. To review now that the name is Ipazia (for example a star or an
  astrolabe, her instruments).
- **Colours**: calm blue for trust and focus, with a warm accent (orange) for the floating
  button so it is easy to find over any app. Must pass WCAG AA contrast.
- **Floating button**: round, 56 dp, bubble symbol, semi-transparent when idle, never covering
  the status bar; the long-press "hide" stays.
- **Tone**: encouraging, never childish (students are 14+).

## Next steps
1. Matteo approves name and direction.
2. Final adaptive icon (foreground vector + background) and floating button artwork in the app.
3. Store graphics: 512 px icon, 1024 × 500 feature image, tablet screenshots.
