# Xenos Shop catalog

`catalog.json` is what the **Xenos Shop** app (`shop/`, package `com.xenos.shop`) shows. The app
downloads it from this repo's `master` branch on raw.githubusercontent.com, so anything merged here
appears in the shop the next time it opens. You don't need to update the shop app itself.

## Adding an app

Add one object to `apps`:

| field         | meaning                                                                 |
|---------------|-------------------------------------------------------------------------|
| `id`          | unique slug, e.g. `issue-42-tip-calculator`                             |
| `name`        | display name                                                            |
| `packageName` | the app's `applicationId`, used to detect Installed / Update            |
| `category`    | free text, e.g. `Tools`, `Music`; the shop builds its filter chips from these |
| `description` | shown on the app's page                                                 |
| `versionName` | shown to the user                                                       |
| `versionCode` | integer; if it's higher than the installed version, the shop offers **Update** |
| `downloadUrl` | a **permanent**, public APK URL, or `null` to list the app as "Soon"   |
| `source`      | `elene-generated` for pipeline-built apps (shows a "Made by Elene" badge), otherwise `owner` |

Use a URL that doesn't expire, such as a GitHub Release asset on this public repo
(`https://github.com/xenos-hackcode/Elene-sifilaucher/releases/download/<tag>/<file>.apk`). A
7-day signed GCS URL stops working in the shop after a week.

The new-app pipeline adds an `elene-generated` entry here automatically after each successful build.
Installs always go through Android's own install prompt. The shop never installs anything silently.
