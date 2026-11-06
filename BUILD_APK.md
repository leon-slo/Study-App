# Get an installable StudyGate APK without Android Studio

This project includes a GitHub Actions workflow that can compile and **debug-sign** a working Android APK automatically in GitHub's hosted build environment.

1. Create a private GitHub repository: https://github.com/new .
2. Extract this ZIP. Upload the *contents* of the `StudyGate-Android` folder (including `.github/workflows/build-apk.yml`) to the repository, preserving the folder structure. GitHub's Upload files page accepts dragging files/folders from your computer.
3. Open the repository's **Actions** tab. If requested, enable workflows. Select **Build StudyGate APK** and **Run workflow**. It also runs on pushes to `main` or `master`.
4. Once the run succeeds, open it. Under **Artifacts**, download `StudyGate-debug-APK` and extract the ZIP to find **app-debug.apk**.
5. Transfer `app-debug.apk` to your Android phone, open it and approve installation from your file manager. Enable the StudyGate Accessibility service only if you trust the project.

If the run fails, inspect its `Build installable debug APK` log. Because this project was created without Android SDK tooling locally, an actual APK build and device installation have not been verified.

**What is an APK artifact?** The artifact that GitHub downloads is a ZIP containing an actual **app-debug.apk**. Do not rename the source ZIP to APK: that would not work.

The app allows WhatsApp, ChatGPT, system functions and emergency calling. It is not a secure or unbreakable device lock and is not suited to use on somebody else's phone.
