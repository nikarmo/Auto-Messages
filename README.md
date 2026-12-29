# AutoMessages

Shows messages from messengers that Android Auto leaves out, and lets you answer them by voice. Requires Android 12 or newer.

- Pick the apps on the phone; messengers are at the top of the list.
- During a drive, their messages show up in Android Auto with the sender's picture, also in groups, the app's original icon and
  its name.
- A dictated reply is typed into the messenger's own notification, so it goes out as if written on the phone.
  When the messenger does not take it, the car says that the reply was not sent.
- When Android Auto loses the connection for a while, messages not heard yet come back with it.
- Unread messages from the last 15 minutes before the drive show up too, unless you turn that off.
- Muted conversations and calls are left out. Each app has settings of its own: leave out groups, let muted conversations through,
  hide the text, leave out messages with certain words.
- **Why didn't it come?** lists the latest notifications with the reason why one was not in the car, without texts or senders.

Notifications are read and passed on only on the phone. The internet is used just to check for a new version of the app.

## Setting up

1. Install the APK and allow what the app asks for. If Android blocks access to notifications: app info, ⋮, **Allow restricted settings**.
2. Once, in the Android Auto settings: tap the version at the bottom until developer settings are offered, open them from ⋮
   and turn on **Unknown sources**. Android Auto then shows messages from apps installed outside Google Play
   ([more from Google](https://developer.android.com/training/cars/testing#unknown-sources)).
   If you can't turn it on, you can install the APK and its updates with [AAEnabler](https://github.com/malebuffy/aaenabler) instead,
   a separate app by another author. AutoMessages then reminds you of it whenever there is a new version.
3. Choose the apps and send a test message. Reply to it: the answer repeats what you wrote.

## Limits

- Replies work only where the messenger's notification on the phone has a reply field.
- Android Auto puts the icon of AutoMessages next to a message in some places; an app cannot change that. That is why the original
  icon is in the picture and the original name next to the sender.
- Android 15 and newer hides notifications with one-time codes from apps like this one.
- Google Play does not accept apps that pass on other apps' notifications to Android Auto.

## Building

```
./gradlew assembleDebug            # app/build/outputs/apk/debug
./gradlew testDebugUnitTest        # tests
./gradlew recordRoborazziDebug     # tests + screenshots in app/build/outputs/roborazzi
```

The **Build AutoMessages APK** workflow runs on changes to `main`, pull requests, `v*` tags and on demand. A build on `main` also
publishes the APK and `version.json` on the download page (`site/`, GitHub Pages with **GitHub Actions** as the source), where the
app looks for updates. Change the base version in `version.txt`. Every build uses the same debug key, which is public on purpose,
so that a new version installs over the old one.

## How it works

`Forwarder` listens to notifications, `core/Incoming` reads them, `core/Conversations` picks out what is new, and `CarNotifier`
posts a copy in the [form that Android Auto requires](https://developer.android.com/training/cars/communication/notification-messaging).
`data/Rules` are the settings of one app and `data/Journal` keeps the reasons. Replies come back through `CarActions` and go to the messenger in `core/Replies`.

The idea comes from [AA Notification Forwarder](https://github.com/ztNFny/AANotificationForwarder); none of its code is used here.
