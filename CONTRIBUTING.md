# Contributing

Deskwizer is for families who own a phone but cannot afford a computer. If a change makes it slower on a
4 GB phone or harder for someone who has never used a computer, it needs a very good reason.

## Before you start

Read [Architecture](docs/architecture.md), above all "Things worth knowing". Most of it was learned the hard way.

## Rules for code

- **Hidden Android calls go into `SystemApi.kt`** and nowhere else. Look methods up by name, and allow for
  other versions having other parameters.
- **The helper does only what it must.** Every call in `IHelper.aidl` is a right that could be misused. Limit
  what it accepts.
- **No new dependency without need.** Its licence must fit ours: MIT, BSD, ISC, Apache-2.0 or similar, no GPL. Add it to
  [Libraries](docs/third-party.md).
- **Nothing runs while the screen is still.** No endless animations, no polling where Android can tell us.
- **Comments say why,** not what.
- **Texts for people go into `strings.xml`,** in plain words. Never say "server", "token" or "helper" to users.

## Before you finish

- Run the tests in [Testing](docs/testing.md), including the ones for a device if you touched Android code.
- Try it: look at the result on a screen, in light and dark.
- Update the documents your change touches, and [CHANGELOG](CHANGELOG.md).
- Never commit keys, the link with the secret, or pictures of a QR code.

## Security problems

Do not open a public issue for them. [SECURITY](SECURITY.md) says how to report one privately.

## Licence

Deskwizer is under the [MIT licence](LICENSE). By contributing you agree that your work is under it too, and
confirm that you have the right to give it. The name and logo have [their own rules](TRADEMARKS.md).
