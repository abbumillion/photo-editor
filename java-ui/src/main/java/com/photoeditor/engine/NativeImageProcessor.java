package com.photoeditor.engine;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import jdk.incubator.foreign.CLinker;
import jdk.incubator.foreign.FunctionDescriptor;
import jdk.incubator.foreign.MemoryAddress;
import jdk.incubator.foreign.MemorySegment;
import jdk.incubator.foreign.ResourceScope;
import jdk.incubator.foreign.SymbolLookup;

public class NativeImageProcessor {

    private static final boolean available;
    private static final CLinker LINKER = CLinker.systemCLinker();
    private static MethodHandle procHandle = null;

    static {
        boolean ok = false;
        try {
            // attempt to load shared library from working dir or library path
            System.loadLibrary("imageproc");
            SymbolLookup lookup = SymbolLookup.loaderLookup();
            var sym = lookup.find("process_image");
            if (sym.isPresent()) {
                procHandle = LINKER.downcallHandle(sym.get(),
                        FunctionDescriptor.ofVoid(CLinker.C_POINTER(), CLinker.C_INT(), CLinker.C_INT(),
                                CLinker.C_FLOAT(), CLinker.C_FLOAT(), CLinker.C_FLOAT(), CLinker.C_FLOAT()));
                ok = true;
            }
        } catch (Throwable t) {
            ok = false;
        }
        available = ok;
    }

    public static boolean isAvailable() {
        return available;
    }

    public static ImageBuffer applyNative(ImageBuffer input, ProcessingParameters params) throws Exception {
        if (!available) throw new IllegalStateException("Native processor not available");

        int width = input.width;
        int height = input.height;
        int len = width * height * 3;

        // allocate native direct ByteBuffer and copy floats
        ByteBuffer bb = ByteBuffer.allocateDirect(len * Float.BYTES).order(ByteOrder.nativeOrder());
        FloatBuffer fb = bb.asFloatBuffer();
        fb.put(input.data);
        // obtain MemorySegment view
        try (ResourceScope scope = ResourceScope.newConfinedScope()) {
            MemorySegment seg = MemorySegment.ofByteBuffer(bb);
            MemoryAddress addr = seg.address();

            // call native function
            procHandle.invokeExact(addr, width, height,
                    params.exposure, params.brightness, params.contrast, params.saturation);

            // read back into ImageBuffer
            ImageBuffer out = new ImageBuffer(width, height);
            // ensure we read from the ByteBuffer's float view
            bb.position(0);
            bb.asFloatBuffer().get(out.data);
            return out;
        }
    }

    // fallback helper that uses native if available else Java implementation
    public static ImageBuffer apply(ImageBuffer input, ProcessingParameters params) {
        try {
            if (isAvailable()) return applyNative(input, params);
        } catch (Throwable t) {
            // fall through to java implementation
        }
        return ImageProcessor.apply(input, params);
    }
}
