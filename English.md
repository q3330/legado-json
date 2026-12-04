<div align="center">

<img width="128" height="128" src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Legado NG" />

# Legado NG

### Next Generation Legado

**Building the next-generation Android reading experience**

An Android reader supporting custom book sources and local books.<br>
Customize reading layouts freely, read with AI assistance, cast distinct voices for characters, and personalize the UI with dynamic themes.

[![GitHub Stars](https://img.shields.io/github/stars/joestar817/legado_NG?style=flat-square&logo=github)](https://github.com/joestar817/legado_NG/stargazers)
[![GitHub Release](https://img.shields.io/github/v/release/joestar817/legado_NG?include_prereleases&style=flat-square&label=release)](https://github.com/joestar817/legado_NG/releases/latest)
[![GitHub Downloads](https://img.shields.io/github/downloads/joestar817/legado_NG/total?style=flat-square&label=downloads)](https://github.com/joestar817/legado_NG/releases)
[![License](https://img.shields.io/github/license/joestar817/legado_NG?style=flat-square)](LICENSE)

**[Latest Release](https://github.com/joestar817/legado_NG/releases/latest)** ·
**[Help Guide](app/src/main/assets/web/help/md/appHelp.md)** ·
**[Changelog](CHANGELOG.md)** ·
**[中文](README.md)**

</div>

## Why Legado NG

- **Modern UI & Dynamic Themes**: Redesigned Compose + NG surfaces with translucent glass, liquid glass, soft glow, and animated backgrounds.
- **AI-Assisted Reading**: Purify text, generate replacement rules, analyze books, build character cards, and chat with AI around what you are reading.
- **Expressive Listening & Native Video**: Manage TTS engines and voices, cast multi-character audio playback, and watch source videos with a native dual-core player.

## Core Capabilities

|  | Feature | Description |
| :---: | --- | --- |
| 📖 | Online & Local Reading | Import custom book sources to search, explore, and switch sources; scan or import local TXT, EPUB, and MOBI files |
| 🗂️ | Bookshelf & History | List/grid layouts, groups, sorting, typed browse history, bookmarks, related works, and hero-cover book detail layout |
| 🎨 | Themes & Visual Systems | Translucent glass, liquid glass, soft glow, animated theme plugins, independent reading color schemes, and floating controls |
| 🌐 | Translation & Glossary | Offline fallback via Google ML Kit, remote AI APIs, and Google Translate; built-in Translation Manager (category dictionary + translation history) synced per source |
| ✨ | AI Reading Assistant | Paragraph/chapter purification, replacement rule generation, book scan & character cards, one-click source debugging/repair, persistent background chat sessions |
| 🎧 | Multi-Role TTS & Native Video | Multi-character TTS with Media3 `Sonic` pitch-preserving speed control, audiobooks, and Media3 + IJKPlayer dual-core native video player (HW/SW toggle, replay/refresh resume, intro/outro skip, OSD, PiP) |
| 🧩 | Sources & Rules | Import, edit, login, group, check, and batch-manage book/RSS sources; manage replacement rules with groups, scopes, and preview |
| 🔌 | AI Services & MCP | Multi-provider AI management, extensible Skills & tool calling, and a built-in localhost/LAN-restricted MCP server ([MCP API](docs/MCP_API.md)) |
| ☁️ | Backup & Smart Cache | WebDAV/local backup & restore (including translation configs, glossaries, and encrypted AI keys); automatic quota-based smart cache cleanup |
| 🛠️ | Debugging & Logs | Step-by-step rule debugger with syntax highlighting, structured debug timelines, sensitive-data-redacted network logs, and log export |

## System Requirements & Package Names

- **Requirements**: **Android 13+ (`minSdk = 33`)**, targeting **Android 16 (`targetSdk = 36`)** with 16 KB ELF/ZIP alignment, predictive back navigation, modern Edge-to-Edge insets, and `arm64-v8a` ABI.
- Coexists independently with original Legado, Reading Sigma, and upstream Legado NG builds (isolated app data).

| Build | Application ID |
| --- | --- |
| Release | `io.legado.json` |
| Debug | `io.legado.json.debug` |

> For developer architecture and module navigation, see [PROJECT_MAP.md](PROJECT_MAP.md).

## Notice

Legado NG provides only the reader, rule engine, and management tools. It does not supply books, book sources, RSS feeds, or third-party content. Users import and configure all external sources themselves and are solely responsible for complying with local laws and verifying source legality.

## Dynamic Theme & Motion Asset Attribution

The "Lakeside Sakura" and "Curious Cats" dynamic themes and the optional "Rain Night" player motion effect adapt community scenes from Steam Wallpaper Engine. This project is free and open-source and does not sell these assets:

- **Lakeside Sakura**: Adapted from [Workshop 3056182945](https://steamcommunity.com/sharedfiles/filedetails/?id=3056182945)
- **Curious Cats**: Adapted from [Workshop 3455074362](https://steamcommunity.com/sharedfiles/filedetails/?id=3455074362)
- **Rain Night**: Adapted from [Workshop 3503882817](https://steamcommunity.com/sharedfiles/filedetails/?id=3503882817)

Copyright remains with the respective original authors. If any rights holder objects, please open an issue or contact us and we will remove or replace the assets promptly.

## Acknowledgements

- [gedoor/legado](https://github.com/gedoor/legado) — Original Legado project and rule ecosystem
- [Luoyacheng/legado-E](https://github.com/Luoyacheng/legado-E) — Reading Sigma, direct upstream codebase
- [Rimchars/legado](https://github.com/Rimchars/legado) — Inspiration for AI multi-character storyboarding and voice casting
- [LegadoTeam/legado](https://github.com/LegadoTeam/legado) & [skybbk1001/legadoT](https://github.com/skybbk1001/legadoT) — Single-file JavaScript book source references
- [HapeLee/legado-with-MD3](https://github.com/HapeLee/legado-with-MD3) — Theme system design references
- [rikkahub/rikkahub](https://github.com/rikkahub/rikkahub) — AI provider management and chat UX references
- All open-source dependencies, asset creators, contributors, and testers

## License

Source code is licensed under [GNU General Public License v3.0](LICENSE). Third-party assets remain subject to their respective authors' rights as noted above.
