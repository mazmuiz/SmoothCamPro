X.PHOTON / FGCAM AI DEPTH MODEL

File:
  depth_model.tflite

Model:
  Intel MiDaS v2.1 Small LiteRT/TensorFlow Lite (Kaggle model variation
  v2-1-small-lite, version 1), MIT License.

Expected preprocessing used by DepthBokeh:
  - RGB, resized to the model input dimensions (normally 256 x 256)
  - float32 NHWC [1, H, W, 3]
  - RGB values scaled to 0..1, then ImageNet normalized:
      mean = [0.485, 0.456, 0.406]
      std  = [0.229, 0.224, 0.225]

Expected output:
  - float32 inverse-depth prediction map (normally 256 x 256)
  - normalized to relative range 0..1 for the photo Bokeh blend

IMPORTANT:
  This model is currently integrated into the still-photo DepthBokeh path.
  The video/Cinematic recorder does not yet run per-frame depth inference.
  Do not claim real-time Cinematic background blur until a video frame pipeline,
  temporal depth smoothing, subject-edge refinement, and device performance
  tests have been implemented.
