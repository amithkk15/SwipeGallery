# SwipeGallery v1.2.0 — Complete source project

This ZIP is a complete Android Studio/GitHub Actions project based on the SwipeGallery v1.1.0 project, with the v1.2.0 source updates applied.

## Included
- Review / Albums / Recycle Bin navigation
- Photos, GIFs and videos loaded from shared Android MediaStore
- Swipe left: request Android shared MediaStore trash
- Swipe right: mark reviewed; original remains in its existing folder
- Swipe up: Android Sharesheet
- Shared MediaStore trash query and restore request on Android 11+
- Album filter and album list
- Dark AMOLED-oriented Compose UI, card movement/rotation, directional action labels and haptic feedback
- Version set to 1.2.0

## Important Android behavior
- On Android 11+, trash and restore use Android's `MediaStore.createTrashRequest`. Android may show its system approval UI. This is expected and cannot be reliably suppressed by an ordinary app.
- On Android 10 and older, this build does not silently permanently delete files. Shared MediaStore trash is not available in the same way, so the app reports that the operation is unsupported.
- Android 13/14+ may grant selected-photo/video access only. The app can only show media that Android has granted it access to.
- Samsung Gallery may apply its own presentation of the shared Android trash; exact Samsung Gallery behavior can vary by One UI version.
- Keep only records a review marker. It does not move, rename, copy or delete originals.
- GIF and video preview behavior depends on Android decoder/device support.

## Build
Open the project in Android Studio, or upload the project contents to the repository root and run the existing Android workflow. The debug APK, if the build succeeds, is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## Validation status
This is a source update, not a claim that a release APK has been built or tested on a physical Samsung device. Run a build and test the trash/restore prompts and media permissions on the target phone before relying on it.
