# Marginalia (working name)

A calm, personal reader for passages from literature, philosophy and poetry, with sources you can check
and a feed you control. This repository is the first Android build: blueprint phases 2–3, plus parts of phase 4.

## Build and run

Requirements: **Android Studio** (Ladybug or newer). It bundles JDK 17+ and the Android SDK.

1. In Android Studio, choose **File › Open** and select this folder. Studio reads
   `gradle/wrapper/gradle-wrapper.properties` and downloads Gradle 8.11.1 on its own.
2. Run the `app` configuration on an emulator or device (Android 8.0 / API 26 or newer).
3. Command line (needs JDK 17+ and `sdk.dir` in `local.properties`): `./gradlew testDebugUnitTest assembleDebug`.

## What works

| Area | Status |
| --- | --- |
| Onboarding: authors (searchable, with "Not sure yet"), themes, moods, intensity, skip | Done |
| Discover: "For you" and "Following" feeds, paging, end-of-feed state, like/save/share, "less like this" with undo, "Why this quote?" | Done |
| Quote detail: attribution status in plain language, citation, edition, translator, rights, editor's note kept separate from the author's words, copy with attribution, report | Done |
| Explore: collections, themes, moods, authors; author pages (follow, hide, works, verified vs. uncertain quotes); theme/mood pages (follow, hide, related, author-interleaved list) | Done |
| Search: authors, works, themes, quote text; ignores accents, case and punctuation; recent searches stored locally, clearable | Done |
| Saved: sort (recent / author / theme), search within saved, unsave with undo | Done |
| Profile: interests, intensity, personalization off switch, show disputed, hidden authors/themes, reset recommendations, history on/off/clear, theme, serif, text size | Done |
| Correction reports | Stored on the device; no endpoint yet |
| Share | Plain text with attribution and uncertainty label; image cards not yet built |
| Offline | Fully offline: catalog is bundled, the app requests no permissions at all |

## Structure

```
app/src/main/
  assets/catalog.json           Draft catalog (public-domain only; see "Catalog rules")
  java/app/marginalia/reader/
    domain/                     Pure Kotlin, unit-tested
      model/                    Quote, Author, Work, Tag, preferences
      recommend/FeedRanker.kt   Rules-based ranking with "why" reasons
      CatalogSearch.kt          Accent- and punctuation-insensitive search
      QuoteFormatter.kt         Source labels and share/copy text
    data/
      catalog/                  JSON parsing + validation; CatalogSource interface (swap in an API later)
      db/                       Room: quote state (like/save/less), view history, reports
      prefs/                    DataStore: interests, feed controls, appearance
      LibraryRepository.kt
    ui/                         Compose screens, one package per destination
app/src/test/                   Ranker, catalog-rule and formatter tests
```

## How the feed ranks quotes

See `FeedRanker.kt`. Each part of the score that can raise a quote also writes the reason shown under "Why this quote?":

- followed author **+3**, each chosen theme **+2** (up to 2), each chosen mood **+1** (up to 2)
- authors and themes of liked or saved quotes: up to **+2.5** / **+1.5**
- "less like this" lowers that author and its themes; the quote itself is removed
- intensity preference: up to −2 / +1.5
- recently seen: up to −4; already saved: −1
- re-ordering spreads authors out; every 5th slot is an exploration pick from the lower half
- disputed quotes are excluded unless the reader opts in; editorial paraphrases never appear in the feed
- with personalization off: an even, author-diversified mix, filters still applied

## Catalog rules (enforced by `CatalogParser` and `CatalogTest`)

A quote is dropped and logged unless it has a known author, a non-empty `source_citation`, a `license_reference`,
and a `rights_status` of `public_domain`, `public_domain_us`, `licensed` or `permission_granted`. A `verified` quote must name a work
by the same author. A `disputed` quote must explain the dispute in `editorial_note`. A quote from a translated work must name its translator.

**The bundled catalog is a draft.** It contains public-domain texts only, but every item still needs a word-for-word
check against the cited edition, and a confirmed rights decision, before release (`reviewed_at` is empty for that reason).
Contemporary authors (Darwish, Bukowski, Camus) are deliberately absent until excerpt and translation rights are settled.

## Not yet built

Accounts and sync, a backend and admin catalog workflow, image share cards, notifications, user folders in Saved,
filtering an author page by work or theme, voice search, and capturing skips as a ranking signal.
