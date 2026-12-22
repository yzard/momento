# Momento

Self-hosted photo and video library for Web, Android and iOS.

[![Android release](https://github.com/yzard/momento/actions/workflows/release.yml/badge.svg)](https://github.com/yzard/momento/releases/latest)
[![Dependency security](https://github.com/yzard/momento/actions/workflows/security.yml/badge.svg)](https://github.com/yzard/momento/actions/workflows/security.yml)
[![MITNC-1.0](https://img.shields.io/badge/license-MITNC--1.0-white)](LICENSE)

## Features

- **Your library, your storage.** Keep originals on your own server; SQLite handles the database.
- **Browse anywhere.** Responsive WebGUI and native Android/iOS clients, with light and dark themes.
- **Find the moment.** Explore a date-based Timeline, albums, people, places and maps.
- **Search your photos.** Find text with OCR and objects with locally generated tags.
- **Back up originals.** Upload photos and videos from Android/iOS with resumable, batched transfers.
- **Import your collection.** Local folders, WebDAV/PhotoSync and Google Photos sidecar metadata.
- **Manage your library.** Review similar images, organize albums and recover items from Trash.
- **Keep AI local.** A separate inference service runs face detection, tagging, OCR and image analysis.

## Screenshots

**WebGUI — Timeline**

![WebGUI Timeline with landscape and portrait sample photos](docs/screenshots/web-timeline.png)

**WebGUI — Places**

![WebGUI Places](docs/screenshots/web-places.png)

| Android — Timeline | Android — Places |
| :---: | :---: |
| <img src="docs/screenshots/android-timeline.png" alt="Android Timeline" width="320"> | <img src="docs/screenshots/android-places.png" alt="Android Places" width="320"> |

Screenshots use a public demo library. [Photo credits](tests/common/resources/readme/README.md).

## Get started

- Deploy the API and local AI service with [Docker Compose](docker-compose.yaml).
- Follow the [setup guide](docs/user-guide.md) to configure storage, credentials and HTTPS.
- Local AI requires an NVIDIA GPU and NVIDIA Container Toolkit.
- Download the signed Android APK from [Releases](https://github.com/yzard/momento/releases/latest).
- Build the native iOS app with the [iOS guide](docs/ios-client.md).

## Development and releases

- [Build and test commands](docs/development.md)
- [Configuration reference](docs/architecture/configuration.md)
- [Android release workflow and screenshot captures](docs/releases.md)
- GitHub Actions publishes a signed APK/AAB and checksums for new Android versions on `main`. See [release checks](docs/releases.md).
- Docker image auto-publishing is currently paused.

Licensed under [MITNC-1.0 (MIT + NO CLAUDE)](LICENSE).
