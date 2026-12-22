# R_34 Player (18+)

An unofficial Android app for browsing and watching videos from rule34video.com.

**Adults only.** The site contains explicit sexual content. Not affiliated with or endorsed by the site.

## Features
- Dark grid of the latest videos with thumbnails, duration and views
- Pull down to refresh
- In-app player with fullscreen
- Blocks page redirects to other sites

## Build
GitHub Actions builds the APK. Open **Actions**, pick the latest run and download **R34-Player**. Signing needs the `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD` repository secrets. Each new run gets a higher version number. Requires Android 7.0 or newer.

## Limitations
Only the first page of videos is loaded. The app reads the site's HTML, so a site redesign can break it.
