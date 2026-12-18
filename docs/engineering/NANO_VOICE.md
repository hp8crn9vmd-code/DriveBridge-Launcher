# DB-P11 | Push-to-talk commands

In the receiver dashboard tap Voice or its suggestion card. Choose Arabic (Jordan) or English (US) and grant microphone access. After permission, tapping Voice starts a single recognition request in the last selected language. Hold Voice for the configured external assistant. Hold the regular dock Home button to return to the launcher and open commands.

Speech requires an on-device Android recognition service and matching language data. No cloud recognition fallback. Typed input uses the same dispatcher. Check Nano queries ML Kit Prompt 1.0.0. If offered, Download requests AICore model provisioning. After installation check again. Cancel or leave the panel to discard results. A system-managed download may continue.

Direct commands include Open apps, Open maps, Open phone, Open music, Next track, Pause music, Resume music, Favorites, Options, Settings, Notifications, Split screen, Open followed by an app name, and Find followed by part of a name. Only an exact unique match launches directly. Search and ambiguous matches show a picker. Free-form text can produce a Gemini Nano suggestion requiring confirmation. A model cannot supply an executable target. No call placement, message sending, automatic unlocking, background hotword, arbitrary third-party UI automation or receiver microphone transport.

Acceptance still needs a supported physical device: check ready and missing model paths, offline language packs, noisy input, permission denial, cancellation during recognition and inference, paired media controls, projection and OEM interruptions. The assistant runs only during visible user interaction. No SDK or host changes. Rollback to 4b169b5.
