Native bridge (Panama + C++)

This project includes a simple C++ image-processing library and a Java wrapper using the Foreign Function & Memory API (Panama).

Prerequisites
- JDK 21 or newer (Panama / jdk.incubator.foreign available)
- g++ toolchain

Build native library

```bash
cd java-ui/native
make
# produces libimageproc.so
```

Run the Java app (ensure library is on LD_LIBRARY_PATH or in working dir)

```bash
# from project root
export LD_LIBRARY_PATH=$(pwd)/java-ui/native:$LD_LIBRARY_PATH
cd java-ui
mvn -Dmaven.test.skip=true javafx:run
```

Notes
- `NativeImageProcessor` will attempt to load `libimageproc.so` at startup. If not found, the Java implementation is used as a fallback.
- The C++ implementation operates on interleaved float RGB buffers (0..1).
- For production use, adjust build flags, consider platform-specific shared lib names, and sign/configure module flags to enable incubator modules when compiling/running with Maven if needed.
