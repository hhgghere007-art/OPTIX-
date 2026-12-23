#!/bin/sh
# Official Google MediaPipe models (Apache-2.0). A checksum mismatch stops the build.
set -e
DIR=app/src/main/assets
BASE=https://storage.googleapis.com/mediapipe-models
mkdir -p $DIR
curl -fL -o $DIR/efficientdet_lite0.tflite $BASE/object_detector/efficientdet_lite0/int8/latest/efficientdet_lite0.tflite
curl -fL -o $DIR/hand_landmarker.task $BASE/hand_landmarker/hand_landmarker/float16/latest/hand_landmarker.task
curl -fL -o $DIR/pose_landmarker_lite.task $BASE/pose_landmarker/pose_landmarker_lite/float16/latest/pose_landmarker_lite.task
sha256sum -c - <<SUMS
59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a  $DIR/pose_landmarker_lite.task
0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb  $DIR/efficientdet_lite0.tflite
fbc2a30080c3c557093b5ddfc334698132eb341044ccee322ccf8bcf3607cde1  $DIR/hand_landmarker.task
SUMS
