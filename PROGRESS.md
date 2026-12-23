# NEXORA OPTIX progress

Version 0.4.0. NOT COMPILED, NOT TESTED. Debug APK is built after all work is complete (manual workflow).

Written: photo, video (pause, quality, audio), front/rear, flash, zoom, focus, exposure,
timer, grid, manual ISO/shutter/focus, gallery (view, share, delete), settings.

Open:
- Camera: white balance, RAW, HDR, lens selection, FPS, stabilization, aspect ratio, storage checks
- Gallery: sort/filter, full file info; files from a previous install are not listed (no media permission)
- Vision, Smart Frame, Pose Coach (check model licences)
- Film Lab, Liquid Glass design system
- Upgrade dependencies and target SDK, module split, tests, release signing, device testing

0.5.0: Vision screen (objects, people, hands, box smoothing) written, not compiled.
Models come from ./fetch-models.sh. Open in Vision: face detection, subject selection, tracking IDs,
GPU delegate, thermal handling. No watch class exists in this object model.

0.6.0: Smart Frame (inside Vision) with unit tests written, not compiled or run.
Uses rule-based composition on detected subjects. Open: horizon level, leading lines,
negative-space analysis, choosing the subject by tap. Next: Pose Coach (separate screen).

0.7.0: Pose Coach (rear camera, 10 original references, saved poses, limb-direction match) written,
not compiled or run. Open: front camera, more poses (side angle, leaning, fashion, seated couple),
head position. Next: Film Lab.

0.8.0: Film Lab (open a photo in Gallery, then Edit) with tests, not compiled or run.
Open: sharpness, free-form crop, EXIF copy to exports, edit state surviving app restart.
Next: Liquid Glass design system, then dependency upgrade and first build.

0.9.0: Liquid Glass theme (levels 0-4) on camera, Vision and Pose panels; fixes default text colour.
Open: custom icons, app icon, animations, accent setting.
Next: dependency upgrade, first CI build, fix compile errors, device testing.

0.10.0: white balance, HDR scene mode, stabilization, 60 FPS request, storage check, app icon.
All capability-checked, not compiled. Waiting on dependency upgrade: RAW. Open: lens selection,
aspect ratio, exposure lock, face detection, sharpness, more poses.

0.11.0: face detection, sharpness, exposure lock, horizon level, 5 more poses; INTERNET removed.
Not compiled. Open: RAW, lens selection, aspect ratio, free-form crop, EXIF on export, front-camera
Pose Coach, tap-to-select subject, gallery sort, dependency upgrade, release signing, device testing.

0.12.0: front-camera Pose Coach, tap to select the Smart Frame subject, gallery filter and sort,
EXIF kept on export. Not compiled. Open: RAW, lens selection, aspect ratio, free-form crop,
dependency upgrade, release signing, first build, device testing.
