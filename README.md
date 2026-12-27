# Filter Reset

An Android app that resets the usage counter stored on the NFC tag of Xiaomi
air purifier filters. Place the phone on the tag, press the button once it
lights up, and follow the live log.

![The app waiting for a filter, ready to reset, and after a reset](docs/screenshots.png)

> **Resetting the counter does not clean the filter.** The purifier will report
> 100% whatever the filter's real condition, so keep track of its age yourself
> and replace it when it is worn.

## Install

1. Download the APK from the [latest release](../../releases/latest).
2. Open it on the phone and allow installation from this source when asked.

You need a phone with NFC and Android 8.0 or newer. The app has no internet
access, no ads and no tracking. It only asks for NFC and vibration.

## Use

1. Turn on NFC and take the filter out of the purifier.
2. Move the phone slowly over the filter's label until the button lights up.
   The NFC antenna is usually in the upper half or the middle of the phone's back.
3. Hold the phone still and press **Reset filter**. One long vibration means it
   worked, three short ones mean it did not.

The old counter value is shown in the log, but the app cannot restore it.

## Compatibility

| Purifier | Status |
|---|---|
| Xiaomi Smart Air Purifier 4 | Tested with two filters |
| 3H, Pro, Pro H, 4 Pro and others | Same method reported to work by [others][article]; not tested with this app |
| Filters without an NFC tag | Not supported |

If you try it on another model, please open an issue and say how it went.

## How it works

1. Check for about half a second that the tag answers steadily.
2. Derive the tag's password from its UID (SHA-1 based) and authenticate.
3. Read the usage counter from page 8. It holds seconds, least significant byte first.
4. Write zeros to page 8, the only page the app ever writes.
5. Read it back to confirm.

Nothing beyond a plain read happens until you press the button. If the tag
refuses the password or stays silent, the app stops instead of trying again,
because some tags lock permanently after several wrong passwords.

## Build

You need JDK 17 or newer and the Android SDK.

```
./gradlew testDebugUnitTest assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`. To sign release builds with
your own key, create `keystore.properties` in the project root with `storeFile`,
`storePassword`, `keyAlias` and `keyPassword`. Git ignores that file and the
keystore; keep it that way.

## Credits

- The idea and the method come from [Breaking Free from DRM: The Story of Hacking
  My Air Purifier][article] on unethical.info.
- That article builds on the reverse engineering done by
  [Flamingo Tech](https://github.com/Flamingo-tech/xiaomi-air-purifier-reverse-engineering)
  and on the password algorithm published by
  [Doegox](https://twitter.com/doegox).
- The app was written in collaboration with [Claude](https://claude.com/claude-code),
  Anthropic's AI assistant, and tested on real filters by the author.

## Disclaimer

This is an independent project, not affiliated with or endorsed by Xiaomi.
Product names are used only to describe compatibility. Use it at your own risk,
on filters you own.

Released under the [MIT License](LICENSE).

[article]: https://unethical.info/2024/01/24/hacking-my-air-purifier/
