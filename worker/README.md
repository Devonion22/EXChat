# Cloudflare worker (inactive)

The Android app no longer calls this Worker. Push relay and signed Cloudinary uploads were removed from the app. Existing in-app notifications and Firebase Realtime Database access rules remain independent of this folder.

The Worker source is retained as an inactive prototype; it is not required to build or run EXChat. Removing this integration from the project does not disable a Worker already deployed in a Cloudflare account.

## Configure basic Cloudinary uploads

The app now uploads directly to Cloudinary with unsigned upload presets. In Cloudinary, create unsigned image and video upload presets. Apply format restrictions and the app's maximum sizes (5 MB profile images, 10 MB chat images, 15 MB voice messages). Do not use an API secret in the Android app.

Set these Gradle properties in your user-level Gradle properties file (usually `%USERPROFILE%\\.gradle\\gradle.properties`):

```properties
CLOUDINARY_CLOUD_NAME=your_cloud_name
CLOUDINARY_IMAGE_UPLOAD_PRESET=your_unsigned_image_preset
CLOUDINARY_VIDEO_UPLOAD_PRESET=your_unsigned_video_preset
```

Unsigned presets are public and can be reused outside the app; the Cloudinary preset's restrictions are the main upload controls. Push notifications delivered while the app is closed are unavailable without a backend relay. Foreground in-app alerts and local notifications continue to work.
