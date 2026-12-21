Tele2 — Privacy-Focused Telegram Client

Open-source communications. Greater privacy. Greater control.

Tele2, also known as TeleTwo, is an unofficial, open-source Telegram client for Android developed by Maclean Of Duart Enterprises Corp.

Forked from XGram, which is based on Telegram X and Telegram's TDLib, Tele2 retains advanced messaging, communication, media management and customization capabilities while reducing reliance on proprietary Google services, tracking frameworks and unnecessary third-party integrations.

Tele2 is an independent project and is not officially affiliated with Telegram, Telegram X or XGram.

Application information| Details
Application| Tele2
Alternative name| TeleTwo
Version| 0.29.3.1818.0
Package| com.macleanofduartenterprises.teletwo
Developer| Maclean Of Duart Enterprises Corp.
Platform| Android
License| GNU GPL v3.0
Release architecture| ARM64-v8a
Base project| XGram
Messaging engine| TDLib
Advertising| None
Google Play Services| Not required
Website| https://macleanofduartenterprises.com

1. Principal features

- Native Telegram messaging through TDLib.
- Multiple Telegram accounts.
- Ghost Mode and enhanced privacy controls.
- Deleted and edited message history.
- Accelerated media and file downloads.
- Chat, channel and music downloads.
- Chat history export.
- Advanced forum topics and communities.
- Story creation and sharing.
- Voice and video communications.
- Message translation tools.
- Local bookmarks.
- Activity inbox and message reminders.
- Extensive interface customization.
- Proxy configuration.
- Google-independent QR scanning.
- Open-source native media processing.

2. Telegram messaging

Tele2 provides access to Telegram's messaging infrastructure through TDLib, supporting private conversations, groups, channels, bots, Saved Messages, media attachments, message forwarding, replies and synchronized Telegram cloud conversations.

Existing Telegram accounts can be used without creating a separate Tele2 account.

3. Multiple accounts

Manage multiple Telegram accounts within a single installation. Switch between personal, professional and business accounts while maintaining their respective conversations, contacts and account settings.

4. Ghost Mode

Ghost Mode provides additional control over activity indicators and message-reading behavior.

Supported controls include:

- Suppression of read receipts where supported.
- Suppression of typing indicators.
- Reduced online-status visibility.
- Mark messages as read when replying.
- Quick Settings access to Ghost Mode.

Ghost Mode does not provide complete anonymity from Telegram's servers or other network infrastructure.

5. Deleted and edited message history

Tele2 retains locally captured copies of deleted messages and previous versions of edited messages.

Deleted messages can remain visible with an identifying indicator, while edited messages can retain their earlier content.

The default retention period inherited from XGram is 30 days, with configurable retention settings. Media can also be retained where available.

This functionality cannot recover messages that were never received or stored by the client.

6. Enhanced download management

Tele2 retains XGram's accelerated download system, designed to improve the handling of large files, videos, photographs, documents and audio collections.

Download acceleration includes prioritizing manually selected files and increasing video buffering ahead of playback.

Actual download speeds depend on Telegram, network conditions, device performance and account restrictions.

7. Chat and channel media downloads

Download available media from conversations, groups and channels for local storage and offline access.

Supported media includes:

- Photographs.
- Videos.
- Music and audio recordings.
- Voice messages.
- Documents.
- Other supported Telegram attachments.

Tele2 is particularly useful for managing large media collections and music channels. Downloads remain subject to content availability and Telegram access permissions.

8. Music and audio player

The integrated media player provides access to Telegram music, audio files and voice recordings.

Downloaded audio can be retained locally for offline listening without requiring a separate proprietary music service.

9. Chat export

Export supported Telegram conversations into locally accessible formats.

Available export formats include:

Format| Purpose
HTML| Browser-readable conversation archive
Plain text| Lightweight, portable message archive

Exports are useful for personal records, business correspondence and local information management.

10. Story creation and sharing

Tele2 includes a dedicated story composer for publishing Telegram Stories.

The story interface supports text composition, photo and video selection, captions and sharing links through supported story content.

Story publishing remains subject to Telegram account capabilities, privacy settings and server-side restrictions.

11. Forum topics

Advanced forum functionality provides a structured interface for Telegram groups containing multiple discussion topics.

Features include:

- Topic lists and tab-based navigation.
- Topic searching and pinning.
- Unread-message counters.
- Mention and reaction counters.
- Topic-specific notifications.
- Topic creation, renaming, closing, hiding and muting.
- Direct message forwarding into topics.
- Topic-specific media and profile information.

12. Telegram communities

Related Telegram chats can be presented through a unified community interface.

Communities display their associated photograph, constituent conversations and organized navigation, simplifying access to larger discussion networks.

13. Activity inbox

The activity inbox consolidates important interactions from multiple conversations.

It includes mentions, replies, reactions and unread activity, with filtering and direct navigation to the relevant message.

Activity can be grouped by date, cleared individually or marked as read collectively.

14. Undo Send

Undo Send introduces a configurable local delay before a message is transmitted to Telegram.

Available delay settings inherited from XGram include:

- Disabled.
- 3 seconds.
- 5 seconds.
- 10 seconds.
- 20 seconds.

During the delay, a message can be restored to the composition field or transmitted immediately.

Messages that have already reached Telegram cannot be recalled through this local delay mechanism.

15. Check In

The Check In feature allows users to configure a scheduled safety notification for a selected conversation.

Optional information can include location, battery level and an expected arrival time. Telegram's scheduled-message infrastructure can deliver the configured notification if the check-in is not completed.

Check In is a convenience feature and is not a replacement for emergency services.

16. Conversation snoozing and reminders

Temporarily postpone conversations until a specified time or supported activity condition.

Individual messages can also be associated with reminders, helping users organize conversations and return to important information later.

17. Bookmarks and Saved Messages

Tele2 provides additional tools for organizing important information, including local bookmarks and Saved Messages grouped by their originating conversations.

These functions are useful for retaining documents, links, instructions, business information and frequently referenced messages.

18. Message management

Advanced message controls include:

- Configurable message action menus.
- Repeat messages.
- Save to Saved Messages.
- Copy photographs.
- Reply privately.
- Display exact message dates.
- Display message identifiers.
- Message filtering.
- Local names for users and conversations.
- Hide messages from blocked users in groups.

19. Message composition

Customize the message composition interface by controlling the visibility of supported buttons, including bot commands, scheduled messages, camera, voice recording and video recording.

Alternative microphone interaction options provide additional flexibility when recording voice messages.

20. Translation

Tele2 retains Telegram and XGram translation interfaces while removing proprietary Google ML Kit language and generative-AI dependencies from the configured build.

Translation availability depends on the selected provider and supported Telegram functionality.

External translation providers may require internet access and transmit submitted text to their respective services. Removing ML Kit does not make every translation operation offline.

21. Voice and video communications

Tele2 retains Telegram's supported voice and video communication capabilities through TDLib, WebRTC and tgcalls.

Communication features include supported voice calls, video calls, voice messages, video messages and native audio/video processing.

Call availability and encryption characteristics depend on the Telegram communication mode being used.

22. Proxy support

Configure supported Telegram proxy connections and network-dependent proxy rules.

Proxy behavior can be adjusted according to Wi-Fi, mobile data and VPN connectivity.

Proxy services are optional and should be selected according to the user's security and privacy requirements.

23. Link privacy

Tele2 retains XGram's link-cleaning functionality, which removes recognized tracking parameters from supported URLs.

The client also supports enhanced previews for links from various social media platforms.

External websites and preview services remain subject to their own privacy policies.

24. QR scanning and authentication

Tele2 replaces proprietary ML Kit QR scanning with the open-source ZXing library.

Supported functions include Telegram QR authentication and QR-code scanning without requiring Google Play Services.

Telegram's own authentication requirements continue to apply.

25. Location and maps

Location functionality uses Android's native LocationManager rather than Google Play Services location APIs.

Map functionality retains MapLibre and OpenStreetMap integration.

Location permissions are required only for applicable location-based functions. Online maps and location sharing may require network access.

26. Interface customization

Tele2 retains extensive appearance customization inherited from XGram and Telegram X.

Customization includes:

- Light and dark themes.
- Material You colors.
- Custom chat backgrounds.
- Alternative icon packs.
- Adjustable message bubble corners.
- Configurable bubble tails.
- Emoji and sticker sizing.
- Custom interface layouts.
- Tele2 application branding.

27. Icon packs

Supported inherited icon collections include XGram Duotone, XGram Line, Solar, Phosphor, MingCute and Pixelarticons.

Third-party icon collections retain their respective licenses and attribution requirements.

28. Tablet and foldable support

Tele2 retains adaptive interface layouts designed for larger Android screens.

Supported devices can display the conversation list and selected conversation side by side, improving usability on tablets and unfolded foldable smartphones.

29. Settings management

The application retains searchable advanced settings and supported configuration backup and restoration functionality.

Users can customize messaging behavior, privacy preferences, download management, appearance and other application-specific options.

30. Privacy and tracking reduction

Tele2 is designed to reduce unnecessary dependencies on proprietary tracking, advertising, analytics and device-verification frameworks.

Component| Tele2 configuration
Firebase Analytics| Removed
Firebase Messaging| Disabled/removed from configured build
Google Play Services| Removed as a required dependency
Google Play Integrity| Removed
Google SafetyNet| Removed
Google Play Billing| Removed
Google Play Updates| Removed
Google reCAPTCHA| Removed
Proprietary ML Kit QR scanning| Replaced with ZXing
Proprietary ML Kit language libraries| Removed
Proprietary ML Kit GenAI libraries| Removed
Huawei push configuration| Removed
Google location services| Replaced with Android LocationManager
MapLibre / OpenStreetMap| Retained
TDLib| Retained
Advertising integration| Not intended

Tele2's privacy-focused architecture does not eliminate Telegram's own server-side data processing or the data practices of optional external services.

31. Notifications without Firebase

Tele2 uses the persistent TDLib connection for message delivery rather than depending on Firebase Cloud Messaging.

Android battery optimization, background-process restrictions and manufacturer-specific power management may affect notification reliability.

Allowing appropriate background operation can improve message delivery when the application is not actively displayed.

32. Communication security

Tele2 uses Telegram's existing communication protocols through TDLib.

Ordinary Telegram cloud conversations use Telegram's client-server encryption architecture. Supported Secret Chats provide Telegram's end-to-end encryption functionality.

Tele2 does not independently replace Telegram's encryption protocols or convert every cloud conversation into an end-to-end encrypted conversation.

33. Native open-source components

Component| Function
TDLib| Telegram messaging and account management
FFmpeg| Audio and video processing
WebRTC| Real-time communication
tgcalls| Telegram calling infrastructure
ZXing| QR-code scanning
MapLibre| Map rendering
OpenStreetMap| Geographic map data
OpenSSL| Cryptographic and networking functions
LevelDB| Local data storage
AndroidX Media| Media playback
libvpx| Video encoding and decoding
tlottie| Animation rendering

Bundled components retain their respective open-source licenses.

34. Installation

1. Install the appropriate Tele2 APK for the device architecture.
2. Open Tele2.
3. Authenticate using an existing or new Telegram account.
4. Configure notification permissions.
5. Configure privacy, download and appearance preferences.
6. Adjust Android background restrictions if necessary.

The supplied release is an ARM64-v8a build. It is not a universal APK.

Google Play Services are not required by the configured Tele2 build.

35. Technical specifications

Component| Specification
Languages| Java, Kotlin, C, C++ and Rust
Build system| Gradle
Java development kit| JDK 25
Android compile SDK| 37
Android SDK requirements| 37 / 37.1
Android Build Tools| 37
Android NDK| 30.0.16248370
CMake| 3.22.1
Messaging engine| TDLib
Native communication| WebRTC / tgcalls
QR library| ZXing
Application ID| com.macleanofduartenterprises.teletwo
Release architecture| arm64-v8a
Source license| GPL v3.0

36. Building from source

The source archive includes the recursively required native source trees and an archive-mode metadata fallback, allowing the project to be built without its original Git object database.

Build requirements

- JDK 25.
- Android SDK Platform 37 / 37.1.
- Android Build Tools 37.
- Android NDK 30.0.16248370.
- CMake 3.22.1.
- Rust.
- Git LFS.
- Perl.
- Ninja.
- Standard Android native compilation prerequisites.

Copy "local.properties.example" to "local.properties" and configure the Android SDK, Rust installation and assigned Telegram API credentials.

Build the ARM64 release using:

"./gradlew :app:assembleLatestArm64Release --no-daemon"

The initial compilation may require substantial time and storage because TDLib, FFmpeg, WebRTC and other native components must be compiled.

37. Release signing

Release signing is configured separately from the public application source.

Copy:

"signature/keystore.properties.example"

To:

"signature/keystore.properties"

Configure the appropriate signing information and enable the "keystore.file" entry in "local.properties".

Private signing keys and credentials must not be distributed publicly. The original signing certificate is required to maintain compatibility with previously installed Tele2 releases.

38. Fork modifications

Tele2 introduces the following changes to the upstream XGram project:

- Independent Tele2 application name and branding.
- Independent Android application package.
- Removal of configured Firebase integrations.
- Removal of required Google Play Services dependencies.
- Removal of proprietary ML Kit integrations.
- Open-source ZXing QR scanning.
- Native Android location handling.
- Removal of Huawei push configuration.
- Dedicated story composition functionality.
- Retention of advanced media downloading and chat export.
- Retention of XGram privacy and customization features.
- Archive-compatible build metadata.
- Source distribution without unnecessary Git history and generated build caches.

39. SHA-256 verification

Tele2-0.29.3.1818.0-arm64-v8a-signed.apk

"c310914d73090ec987c8eb65e5edc94797033195c32270eb6ff95569f414d3a1"

Tele2-5.6-Luna-Source-Fixes.zip

"1b789d562f55d7c0b6f3b7752ce7cd7402c594325164f9a4cd5f34337e97ad9d"

Verify the release files on Ubuntu or Linux using:

"sha256sum Tele2-0.29.3.1818.0-arm64-v8a-signed.apk"

"sha256sum Tele2-5.6-Luna-Source-Fixes.zip"

40. Licensing, acknowledgments and development philosophy

Tele2 is distributed under the GNU General Public License version 3.0, maintaining the upstream project's open-source licensing.

Acknowledgments

Tele2 acknowledges the developers and contributors of the projects upon which it is built:

- XGram by Fahad Ali Javed: https://github.com/fahadalijaved/XGram
- Telegram X by Vyacheslav Krylov and contributors: https://github.com/TGX-Android/Telegram-X
- Telegram Database Library: https://github.com/tdlib/td
- AyuGram: https://github.com/AyuGram
- NagramX: https://github.com/risin42/NagramX
- exteraGram and its contributors.
- ZXing: https://github.com/zxing/zxing
- FFmpeg, WebRTC, MapLibre, OpenStreetMap and their respective contributors.

Original copyright notices and third-party licensing requirements remain applicable.

See "LICENSE" and "docs/THIRDPARTY.md" for additional licensing information.

Development philosophy

Tele2 is developed to provide greater control over digital communications, reduce unnecessary dependence on proprietary technology, protect user privacy and preserve the freedom to study, modify and redistribute software.

Open-source communications. Greater privacy. Greater control.

Fork modifications developed by Maclean Of Duart Enterprises Corp. — 2026.

https://macleanofduartenterprises.com

Distributed under the GNU General Public License v3.0.
