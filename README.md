# SwipeGallery — media review companion

SwipeGallery is a companion to Samsung Gallery, not a replacement. It reads existing shared phone media through Android MediaStore. It does not import, move, or duplicate the originals.

## Included in this build
- One review feed combining photos, animated GIFs, and videos.
- Folder/album filter based on each item's MediaStore relative path (Camera, Screenshots, WhatsApp, Downloads, and other indexed folders).
- GIF rendering through Coil's GIF decoder.
- Video preview frames through Coil's video frame decoder. This build shows a preview frame; it does not provide full in-app video playback.
- Swipe left / Delete requests deletion using Android's system confirmation on Android 11+.
- Swipe right / Keep marks an item reviewed in app-private preferences. **The original stays exactly where it is in shared storage.**
- Swipe up / Share opens the native Android Sharesheet with the original media URI.
- Undo for the most recent Keep action.
- Refresh and GitHub Actions debug APK workflow.

## Build with GitHub Actions
1. Create a GitHub repository and upload/push the contents of this folder.
2. Push to the `main` branch, or open **Actions → Android APK → Run workflow**.
3. Open the completed workflow run and download the `SwipeGallery-debug` artifact.
4. Install the APK on your Android phone and grant the requested media permissions.

The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Java 17, and compile SDK 35. Open the folder in a current Android Studio release if building locally.

## Important storage and permission behaviour
- Keep is non-destructive: it records only a review marker in app-private preferences. It does not create a new folder or move/copy the media.
- Delete is destructive only after the user confirms Android's system delete prompt. SwipeGallery cannot bypass that prompt.
- Share sends the existing content URI to the selected app; it does not create a second permanent copy itself. The receiving app may make its own copy according to its behaviour.
- Android 14+ can grant access to selected media only. To see the full library, choose full photo and video access in the Android permission prompt/settings. If selected-only access is granted, only accessible items can appear.
- MediaStore only lists media indexed and accessible to the app. Cloud-only items that have not been downloaded/indexed locally may not appear.
- The video card displays a frame preview. Native playback can be added in a later iteration.
- Review markers are stored against media URIs. If an item is moved/re-imported and its URI changes, it may appear unreviewed.

## Test safely
This is a test build, not a production release. First test Keep, Undo, GIF display, video preview, and Share on non-critical files. Do not test Delete on anything you need to keep. The Android system confirmation is the final safeguard for deletion.
