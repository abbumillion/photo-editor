package com.photoeditor.engine;

public class ProcessingParameters {

    public float exposure = 0f;
    public float brightness = 0f;
    // 1.0 = neutral. <1 desaturate, >1 saturate
    public float saturation = 1.0f;
    // 1.0 = neutral. >1 increases contrast, 0..1 lowers contrast
    public float contrast = 1.0f;

    public ProcessingParameters copy() {
        ProcessingParameters p = new ProcessingParameters();
        p.exposure = this.exposure;
        p.brightness = this.brightness;
        p.saturation = this.saturation;
        p.contrast = this.contrast;
        return p;
    }
}