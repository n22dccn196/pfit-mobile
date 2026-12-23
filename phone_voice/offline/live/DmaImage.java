package vn.e07.voice;

import android.graphics.Bitmap;

/** Android image preprocessing for the DMA-2B LFM3 vision tower. */
public final class DmaImage {
    private static final int PATCH_SIZE = 16;
    private static final int MERGE_SIZE = 2;
    private static final int TEMPORAL_PATCH_SIZE = 2;

    private DmaImage() {}

    /**
     * Resize to the requested patch grid and emit LFM3 patch rows.
     *
     * <p>Rows follow upstream patchify order: merged-grid row, merged-grid column,
     * inner merge row, inner merge column, then RGB channel, temporal duplicate,
     * patch row, and patch column. Pixels are RGB normalized from [0,255] to
     * [-1,1], matching image_mean=image_std=0.5 and rescale_factor=1/255.
     * Each row therefore contains 3*2*16*16 floats.</p>
     */
    public static float[] patches(Bitmap bitmap, int h, int w) {
        if (bitmap == null) throw new IllegalArgumentException("bitmap is null");
        if (h <= 0 || w <= 0 || (h & 1) != 0 || (w & 1) != 0) {
            throw new IllegalArgumentException("patch grid dimensions must be positive and even");
        }
        final int imageHeight = Math.multiplyExact(h, PATCH_SIZE);
        final int imageWidth = Math.multiplyExact(w, PATCH_SIZE);
        Bitmap scaled = (bitmap.getWidth() == imageWidth && bitmap.getHeight() == imageHeight)
                ? bitmap : Bitmap.createScaledBitmap(bitmap, imageWidth, imageHeight, true);
        int[] pixels = new int[Math.multiplyExact(imageWidth, imageHeight)];
        scaled.getPixels(pixels, 0, imageWidth, 0, 0, imageWidth, imageHeight);
        if (scaled != bitmap) scaled.recycle();

        final int rowLength = 3 * TEMPORAL_PATCH_SIZE * PATCH_SIZE * PATCH_SIZE;
        float[] out = new float[Math.multiplyExact(Math.multiplyExact(h, w), rowLength)];
        int dst = 0;
        for (int mergedY = 0; mergedY < h / MERGE_SIZE; mergedY++) {
            for (int mergedX = 0; mergedX < w / MERGE_SIZE; mergedX++) {
                for (int innerY = 0; innerY < MERGE_SIZE; innerY++) {
                    for (int innerX = 0; innerX < MERGE_SIZE; innerX++) {
                        int patchY = mergedY * MERGE_SIZE + innerY;
                        int patchX = mergedX * MERGE_SIZE + innerX;
                        for (int channel = 0; channel < 3; channel++) {
                            for (int temporal = 0; temporal < TEMPORAL_PATCH_SIZE; temporal++) {
                                for (int py = 0; py < PATCH_SIZE; py++) {
                                    int pixelBase = (patchY * PATCH_SIZE + py) * imageWidth + patchX * PATCH_SIZE;
                                    for (int px = 0; px < PATCH_SIZE; px++) {
                                        int color = pixels[pixelBase + px];
                                        int value = channel == 0 ? (color >>> 16) & 0xff
                                                : channel == 1 ? (color >>> 8) & 0xff : color & 0xff;
                                        out[dst++] = value * (2.0f / 255.0f) - 1.0f;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return out;
    }
}
