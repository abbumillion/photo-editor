package com.photoeditor.ui;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import java.util.Deque;
import java.util.LinkedList;
import java.util.concurrent.atomic.AtomicReference;

import com.photoeditor.engine.FXImageConverter;
import com.photoeditor.engine.ImageBuffer;
import com.photoeditor.engine.ImageProcessor;
import com.photoeditor.engine.NativeImageProcessor;
import com.photoeditor.engine.ProcessingParameters;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Slider;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.control.ScrollPane;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.stage.Window;
import javafx.stage.Window;

import com.photoeditor.filters.ImageFilter;
import com.photoeditor.filters.GrayscaleFilter;
import com.photoeditor.filters.InvertFilter;
import com.photoeditor.filters.SepiaFilter;

public class MainController {

    @FXML
    public ImageView imageView;

    @FXML
    public ScrollPane scrollPane;

    @FXML
    public Slider exposureSlider;

    @FXML
    public Slider brightnessSlider;

    @FXML
    public Slider contrastSlider;

    @FXML
    public Slider saturationSlider;

    @FXML
    public MenuItem openMenuItem;

    @FXML
    public ProgressBar progressBar;

    @FXML
    public ComboBox<String> filterComboBox;

    @FXML
    public Button addFilterButton;

    @FXML
    public ListView<String> filterListView;

    @FXML
    public Button removeFilterButton;

    @FXML
    public Label statusLabel;

    @FXML
    public Canvas histogramCanvas;

    @FXML
    public MenuItem undoMenuItem;

    @FXML
    public MenuItem redoMenuItem;

    @FXML
    public MenuItem lightThemeMenuItem;

    @FXML
    public MenuItem darkThemeMenuItem;

    private ImageBuffer originalBuffer;
    private ImageBuffer previewBuffer;
    private File currentFile;
    private final int previewMaxDim = 1024;
    
    private void exportFullResolution() {
        if (currentFile == null) return;

        // choose output file
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Image");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("PNG", "*.png"),
                new FileChooser.ExtensionFilter("JPEG", "*.jpg")
        );
        File out = chooser.showSaveDialog(imageView.getScene().getWindow());
        if (out == null) return;

        // run export in background
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                // decode raw to temporary PNG if needed
                File decoded = currentFile;
                String name = currentFile.getName().toLowerCase();
                if (name.endsWith(".raw")) {
                    File tmp = File.createTempFile("decoded_", ".png");
                    ProcessBuilder pb = findRawDecoder(currentFile.getParentFile(), tmp);
                    pb.redirectErrorStream(true);
                    Process p = pb.start();
                    // capture output
                    String outLog = new String(p.getInputStream().readAllBytes());
                    int rc = p.waitFor();
                    if (rc != 0) throw new RuntimeException("rawdecode failed: " + outLog);
                    decoded = tmp;
                }

                // load full resolution image
                Image full = new Image(decoded.toURI().toString());
                ImageBuffer fullBuf = FXImageConverter.fromFX(full);

                // apply processing (native if available)
                ImageBuffer outBuf = NativeImageProcessor.apply(fullBuf, params);

                // apply filters
                for (ImageFilter f : activeFilters) f.apply(outBuf);

                // convert to BufferedImage and write using ImageIO
                java.awt.image.BufferedImage bimg = new java.awt.image.BufferedImage(outBuf.width, outBuf.height, java.awt.image.BufferedImage.TYPE_INT_RGB);
                int idx = 0;
                for (int y = 0; y < outBuf.height; y++) {
                    for (int x = 0; x < outBuf.width; x++) {
                        int r = Math.max(0, Math.min(255, (int) (outBuf.data[idx++] * 255f)));
                        int g = Math.max(0, Math.min(255, (int) (outBuf.data[idx++] * 255f)));
                        int b = Math.max(0, Math.min(255, (int) (outBuf.data[idx++] * 255f)));
                        int rgb = (r << 16) | (g << 8) | b;
                        bimg.setRGB(x, y, rgb);
                    }
                }

                String fmt = out.getName().toLowerCase().endsWith(".jpg") || out.getName().toLowerCase().endsWith(".jpeg") ? "jpg" : "png";
                javax.imageio.ImageIO.write(bimg, fmt, out);
                return null;
            }
        };

        task.setOnRunning(e -> Platform.runLater(() -> { progressBar.setVisible(true); statusLabel.setText("Exporting..."); }));
        task.setOnSucceeded(e -> Platform.runLater(() -> { progressBar.setVisible(false); statusLabel.setText("Export done"); }));
        task.setOnFailed(e -> Platform.runLater(() -> { progressBar.setVisible(false); statusLabel.setText("Export failed: " + task.getException().getMessage()); }));

        Thread t = new Thread(task, "export");
        t.setDaemon(true);
        t.start();
    }
    private final ProcessingParameters params = new ProcessingParameters();

    private final AtomicReference<Task<ImageBuffer>> currentTask = new AtomicReference<>();

    private final List<ImageFilter> activeFilters = new ArrayList<>();
    private final Deque<StateSnapshot> undoStack = new LinkedList<>();
    private final Deque<StateSnapshot> redoStack = new LinkedList<>();

    private static class StateSnapshot {
        public final ProcessingParameters params;
        public final List<String> filters;

        public StateSnapshot(ProcessingParameters p, List<ImageFilter> activeFilters) {
            this.params = p.copy();
            this.filters = new ArrayList<>();
            for (ImageFilter f : activeFilters) this.filters.add(f.getName());
        }
    }

    private void pushState() {
        // push current state to undo, clear redo
        undoStack.push(new StateSnapshot(params, activeFilters));
        redoStack.clear();
        updateUndoRedoMenu();
    }

    private void performUndo() {
        if (undoStack.isEmpty()) return;
        StateSnapshot snap = undoStack.pop();
        // push current to redo
        redoStack.push(new StateSnapshot(params, activeFilters));
        restoreSnapshot(snap);
        updateUndoRedoMenu();
    }

    private void performRedo() {
        if (redoStack.isEmpty()) return;
        StateSnapshot snap = redoStack.pop();
        undoStack.push(new StateSnapshot(params, activeFilters));
        restoreSnapshot(snap);
        updateUndoRedoMenu();
    }

    private void restoreSnapshot(StateSnapshot snap) {
        // restore params
        params.exposure = snap.params.exposure;
        params.brightness = snap.params.brightness;
        params.contrast = snap.params.contrast;
        params.saturation = snap.params.saturation;

        // update sliders on FX thread
        Platform.runLater(() -> {
            exposureSlider.setValue(params.exposure);
            brightnessSlider.setValue(params.brightness);
            contrastSlider.setValue(params.contrast);
            saturationSlider.setValue(params.saturation);

            // restore filters
            activeFilters.clear();
            filterListView.getItems().clear();
            for (String name : snap.filters) {
                ImageFilter f = createFilterByName(name);
                if (f != null) {
                    activeFilters.add(f);
                    filterListView.getItems().add(f.getName());
                }
            }
            scheduleProcess();
        });
    }

    private ImageFilter createFilterByName(String name) {
        if ("Grayscale".equals(name)) return new GrayscaleFilter();
        if ("Invert".equals(name)) return new InvertFilter();
        if ("Sepia".equals(name)) return new SepiaFilter();
        return null;
    }

    private void updateUndoRedoMenu() {
        Platform.runLater(() -> {
            if (undoMenuItem != null) undoMenuItem.setDisable(undoStack.isEmpty());
            if (redoMenuItem != null) redoMenuItem.setDisable(redoStack.isEmpty());
        });
    }

    private void applyTheme(String cssPath) {
        if (imageView == null || imageView.getScene() == null) return;
        var scene = imageView.getScene();
        scene.getStylesheets().clear();
        scene.getStylesheets().add(getClass().getResource(cssPath).toExternalForm());
    }

    @FXML
    public MenuItem exportMenuItem;

    @FXML
    public void initialize() {

        // Initialize slider defaults
        exposureSlider.setValue(params.exposure);
        brightnessSlider.setValue(params.brightness);
        contrastSlider.setValue(params.contrast);
        saturationSlider.setValue(params.saturation);

        // Wire open
        openMenuItem.setOnAction(e -> openImage());
        exportMenuItem.setOnAction(e -> exportFullResolution());

        // Bind ImageView fit size to ScrollPane viewport so image fits the available area
        if (scrollPane != null) {
            scrollPane.viewportBoundsProperty().addListener((obs, oldB, newB) -> {
                if (newB != null) {
                    imageView.setFitWidth(newB.getWidth());
                    imageView.setFitHeight(newB.getHeight());
                }
            });
        }

        // Setup filter UI
        filterComboBox.getItems().addAll("Grayscale", "Invert", "Sepia");
        filterComboBox.getSelectionModel().selectFirst();

        addFilterButton.setOnAction(e -> {
            String sel = filterComboBox.getSelectionModel().getSelectedItem();
            ImageFilter f = null;
            if ("Grayscale".equals(sel)) f = new GrayscaleFilter();
            else if ("Invert".equals(sel)) f = new InvertFilter();
            else if ("Sepia".equals(sel)) f = new SepiaFilter();
            if (f != null) {
                pushState();
                activeFilters.add(f);
                filterListView.getItems().add(f.getName());
                scheduleProcess();
            }
        });

        removeFilterButton.setOnAction(e -> {
            int idx = filterListView.getSelectionModel().getSelectedIndex();
            if (idx >= 0 && idx < activeFilters.size()) {
                pushState();
                activeFilters.remove(idx);
                filterListView.getItems().remove(idx);
                scheduleProcess();
            }
        });

        // Live preview while dragging (fast), and full update + undo snapshot on release
        exposureSlider.valueProperty().addListener((obs, o, n) -> {
            params.exposure = n.floatValue();
            schedulePreview();
        });
        exposureSlider.valueChangingProperty().addListener((obs, wasChanging, isChanging) -> {
            if (!isChanging) {
                pushState();
                params.exposure = (float) exposureSlider.getValue();
                scheduleProcess();
            }
        });

        brightnessSlider.valueProperty().addListener((obs, o, n) -> {
            params.brightness = n.floatValue();
            schedulePreview();
        });
        brightnessSlider.valueChangingProperty().addListener((obs, wasChanging, isChanging) -> {
            if (!isChanging) {
                pushState();
                params.brightness = (float) brightnessSlider.getValue();
                scheduleProcess();
            }
        });

        contrastSlider.valueProperty().addListener((obs, o, n) -> {
            params.contrast = n.floatValue();
            schedulePreview();
        });
        contrastSlider.valueChangingProperty().addListener((obs, wasChanging, isChanging) -> {
            if (!isChanging) {
                pushState();
                params.contrast = (float) contrastSlider.getValue();
                scheduleProcess();
            }
        });

        saturationSlider.valueProperty().addListener((obs, o, n) -> {
            params.saturation = n.floatValue();
            schedulePreview();
        });
        saturationSlider.valueChangingProperty().addListener((obs, wasChanging, isChanging) -> {
            if (!isChanging) {
                pushState();
                params.saturation = (float) saturationSlider.getValue();
                scheduleProcess();
            }
        });
    }

    private void openImage() {
        Window window = imageView.getScene().getWindow();
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open Image");
        chooser.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg"),
            new FileChooser.ExtensionFilter("Camera RAW and RAW", "*.raw", "*.cr2", "*.nef", "*.arw", "*.raf", "*.rw2", "*.dng"),
            new FileChooser.ExtensionFilter("All Files", "*.*")
        );
        File file = chooser.showOpenDialog(window);
        if (file == null) return;

        currentFile = file;

        String name = file.getName().toLowerCase();
        try {
            if (name.endsWith(".raw")) {
                // Ask user for dimensions and format
                Optional<String> dimOpt = new TextInputDialog("4000x3000").showAndWait();
                if (dimOpt.isEmpty()) return;
                String[] parts = dimOpt.get().toLowerCase().split("x");
                if (parts.length != 2) return;
                int w = Integer.parseInt(parts[0].trim());
                int h = Integer.parseInt(parts[1].trim());

                ChoiceDialog<String> choice = new ChoiceDialog<>("RGB8", "RGB8", "RGB16");
                choice.setTitle("Pixel Format");
                choice.setHeaderText("Select raw pixel format");
                Optional<String> fmt = choice.showAndWait();
                if (fmt.isEmpty()) return;

                previewBuffer = loadRawPreview(file, w, h, fmt.get());
                if (previewBuffer == null) {
                    showError("Failed to load raw preview");
                    return;
                }

                imageView.setImage(FXImageConverter.toFX(previewBuffer));
                statusLabel.setText("Loaded RAW: " + file.getName());
                scheduleProcess();
            } else {
                // load a downscaled preview Image to reduce memory
                Image previewFx = new Image(file.toURI().toString(), previewMaxDim, previewMaxDim, true, true);
                previewBuffer = FXImageConverter.fromFX(previewFx);
                imageView.setImage(previewFx);
                statusLabel.setText("Loaded: " + file.getName());
                scheduleProcess();
            }
            // handle camera RAW formats by decoding via native rawdecode
            if (!name.endsWith(".raw") && !name.endsWith(".png") && !name.endsWith(".jpg") && !name.endsWith(".jpeg") ) {
                // attempt to decode via native rawdecode into our custom RGB8 binary
                File tmp = File.createTempFile("decoded_", ".rgbraw");
                ProcessBuilder pb = new ProcessBuilder("./native/rawdecode", currentFile.getAbsolutePath(), tmp.getAbsolutePath());
                pb.directory(new File("./"));
                Process p = pb.start();
                int rc = p.waitFor();
                if (rc != 0) throw new RuntimeException("rawdecode failed");
                ImageBuffer dec = loadDecodedPreview(tmp);
                if (dec == null) throw new RuntimeException("decoded preview load failed");
                previewBuffer = dec;
                imageView.setImage(FXImageConverter.toFX(previewBuffer));
                statusLabel.setText("Loaded (decoded): " + file.getName());
                scheduleProcess();
            }
        } catch (Exception ex) {
            showError("Error loading image: " + ex.getMessage());
        }
    }

    private void showError(String msg) {
        Platform.runLater(() -> {
            Alert a = new Alert(AlertType.ERROR);
            a.setHeaderText("Error");
            a.setContentText(msg);
            a.showAndWait();
        });
    }

    private ImageBuffer loadRawPreview(File file, int width, int height, String fmt) throws IOException {
        byte[] bytes = Files.readAllBytes(file.toPath());
        int bpp = fmt.equals("RGB16") ? 6 : 3;
        long expected = (long) width * height * bpp;
        if (bytes.length < expected) return null;

        // compute scale factor to fit previewMaxDim
        int scale = Math.max(1, (int) Math.ceil(Math.max((double) width / previewMaxDim, (double) height / previewMaxDim)));
        int pw = width / scale;
        int ph = height / scale;
        ImageBuffer preview = new ImageBuffer(pw, ph);

        if (bpp == 3) {
            // RGB8
            for (int py = 0; py < ph; py++) {
                for (int px = 0; px < pw; px++) {
                    long rsum = 0, gsum = 0, bsum = 0;
                    int count = 0;
                    for (int yy = 0; yy < scale; yy++) {
                        int iy = py * scale + yy;
                        for (int xx = 0; xx < scale; xx++) {
                            int ix = px * scale + xx;
                            int idx = (iy * width + ix) * 3;
                            if (idx + 2 >= bytes.length) continue;
                            int r = bytes[idx] & 0xff;
                            int g = bytes[idx + 1] & 0xff;
                            int b = bytes[idx + 2] & 0xff;
                            rsum += r; gsum += g; bsum += b;
                            count++;
                        }
                    }
                    int index = (py * pw + px) * 3;
                    if (count == 0) count = 1;
                    preview.data[index] = (float) (rsum / (double) (count * 255.0));
                    preview.data[index + 1] = (float) (gsum / (double) (count * 255.0));
                    preview.data[index + 2] = (float) (bsum / (double) (count * 255.0));
                }
            }
        } else {
            // RGB16, assume little-endian unsigned
            ByteBuffer bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            ShortBuffer sb = bb.asShortBuffer();
            for (int py = 0; py < ph; py++) {
                for (int px = 0; px < pw; px++) {
                    long rsum = 0, gsum = 0, bsum = 0;
                    int count = 0;
                    for (int yy = 0; yy < scale; yy++) {
                        int iy = py * scale + yy;
                        for (int xx = 0; xx < scale; xx++) {
                            int ix = px * scale + xx;
                            int idx = (iy * width + ix) * 3;
                            int sidx = idx * 2; // bytes -> shorts
                            if (sidx + 5 >= bytes.length) continue;
                            int r = sb.get((sidx) / 2) & 0xffff;
                            int g = sb.get((sidx + 2) / 2) & 0xffff;
                            int b = sb.get((sidx + 4) / 2) & 0xffff;
                            rsum += r; gsum += g; bsum += b;
                            count++;
                        }
                    }
                    int index = (py * pw + px) * 3;
                    if (count == 0) count = 1;
                    preview.data[index] = (float) (rsum / (double) (count * 65535.0));
                    preview.data[index + 1] = (float) (gsum / (double) (count * 65535.0));
                    preview.data[index + 2] = (float) (bsum / (double) (count * 65535.0));
                }
            }
        }

        return preview;
    }

    private ImageBuffer loadDecodedPreview(File decodedFile) throws IOException {
        byte[] bytes = Files.readAllBytes(decodedFile.toPath());
        if (bytes.length < 8) return null;
        ByteBuffer bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int width = bb.getInt(0);
        int height = bb.getInt(4);
        int header = 8;
        long expected = (long) width * height * 3;
        if (bytes.length - header < expected) return null;

        int scale = Math.max(1, (int) Math.ceil(Math.max((double) width / previewMaxDim, (double) height / previewMaxDim)));
        int pw = width / scale;
        int ph = height / scale;
        ImageBuffer preview = new ImageBuffer(pw, ph);

        for (int py = 0; py < ph; py++) {
            for (int px = 0; px < pw; px++) {
                long rsum = 0, gsum = 0, bsum = 0;
                int count = 0;
                for (int yy = 0; yy < scale; yy++) {
                    int iy = py * scale + yy;
                    for (int xx = 0; xx < scale; xx++) {
                        int ix = px * scale + xx;
                        int idx = header + (iy * width + ix) * 3;
                        if (idx + 2 >= bytes.length) continue;
                        int r = bytes[idx] & 0xff;
                        int g = bytes[idx + 1] & 0xff;
                        int b = bytes[idx + 2] & 0xff;
                        rsum += r; gsum += g; bsum += b;
                        count++;
                    }
                }
                int index = (py * pw + px) * 3;
                if (count == 0) count = 1;
                preview.data[index] = (float) (rsum / (double) (count * 255.0));
                preview.data[index + 1] = (float) (gsum / (double) (count * 255.0));
                preview.data[index + 2] = (float) (bsum / (double) (count * 255.0));
            }
        }

        return preview;
    }

    // Find a rawdecode executable in likely locations and build ProcessBuilder
    private ProcessBuilder findRawDecoder(File fileDir, File outFile) {
        // prefer target/native/rawdecode, then native/rawdecode, then ./rawdecode
        String[] candidates = new String[] {
            "target/native/rawdecode",
            "native/rawdecode",
            "./rawdecode",
            "rawdecode"
        };
        for (String c : candidates) {
            File f = new File(c);
            if (f.exists() && f.canExecute()) {
                return new ProcessBuilder(f.getPath(), currentFile.getAbsolutePath(), outFile.getAbsolutePath());
            }
        }
        // fallback: try working dir + native
        return new ProcessBuilder("./native/rawdecode", currentFile.getAbsolutePath(), outFile.getAbsolutePath());
    }

    private void drawHistogram(ImageBuffer buffer) {
        if (histogramCanvas == null || buffer == null) return;
        GraphicsContext gc = histogramCanvas.getGraphicsContext2D();
        int w = (int) histogramCanvas.getWidth();
        int h = (int) histogramCanvas.getHeight();
        gc.setFill(Color.web("#222"));
        gc.fillRect(0,0,w,h);

        int[] hr = new int[256];
        int[] hg = new int[256];
        int[] hb = new int[256];
        for (int i = 0; i < buffer.data.length; i += 3) {
            int r = Math.max(0, Math.min(255, (int) (buffer.data[i] * 255f)));
            int g = Math.max(0, Math.min(255, (int) (buffer.data[i+1] * 255f)));
            int b = Math.max(0, Math.min(255, (int) (buffer.data[i+2] * 255f)));
            hr[r]++;
            hg[g]++;
            hb[b]++;
        }

        int max = 1;
        for (int i = 0; i < 256; i++) max = Math.max(max, Math.max(hr[i], Math.max(hg[i], hb[i])));

        double barW = w / 256.0;

        // draw R
        for (int i = 0; i < 256; i++) {
            double bh = (hr[i] / (double) max) * h;
            gc.setFill(Color.rgb(255,0,0,0.6));
            gc.fillRect(i * barW, h - bh, barW, bh);
        }
        // draw G
        for (int i = 0; i < 256; i++) {
            double bh = (hg[i] / (double) max) * h;
            gc.setFill(Color.rgb(0,255,0,0.5));
            gc.fillRect(i * barW, h - bh, barW, bh);
        }
        // draw B
        for (int i = 0; i < 256; i++) {
            double bh = (hb[i] / (double) max) * h;
            gc.setFill(Color.rgb(0,150,255,0.5));
            gc.fillRect(i * barW, h - bh, barW, bh);
        }
    }

    private void scheduleProcess() {
        if (previewBuffer == null) return;

        // Cancel previous
        Task<ImageBuffer> prev = currentTask.getAndSet(null);
        if (prev != null && !prev.isDone()) prev.cancel();

        Task<ImageBuffer> task = new Task<>() {
            @Override
            protected ImageBuffer call() throws Exception {
                updateMessage("Processing...");
                // process preview buffer only for UI responsiveness
                ImageBuffer out = NativeImageProcessor.apply(previewBuffer, params);

                // Apply filters in order
                for (ImageFilter f : activeFilters) {
                    if (isCancelled()) break;
                    f.apply(out);
                }
                return out;
            }
        };

        task.setOnScheduled(e -> {
            Platform.runLater(() -> {
                progressBar.setVisible(true);
                progressBar.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
                statusLabel.setText("Rendering...");
            });
        });

        task.setOnSucceeded(e -> {
            ImageBuffer out = task.getValue();
            Image img = FXImageConverter.toFX(out);
            imageView.setImage(img);
            drawHistogram(out);
            progressBar.setVisible(false);
            statusLabel.setText("Done");
            currentTask.compareAndSet(task, null);
        });

        task.setOnCancelled(e -> {
            progressBar.setVisible(false);
            statusLabel.setText("Cancelled");
            currentTask.compareAndSet(task, null);
        });

        task.setOnFailed(e -> {
            progressBar.setVisible(false);
            statusLabel.setText("Error: " + task.getException().getMessage());
            currentTask.compareAndSet(task, null);
        });

        currentTask.set(task);
        Thread t = new Thread(task, "image-render");
        t.setDaemon(true);
        t.start();
    }

    // Fast preview used while dragging sliders. Uses Java processor for lower latency and no undo snapshot.
    private void schedulePreview() {
        if (previewBuffer == null) return;

        Task<ImageBuffer> prev = currentTask.getAndSet(null);
        if (prev != null && !prev.isDone()) prev.cancel();

        Task<ImageBuffer> task = new Task<>() {
            @Override
            protected ImageBuffer call() throws Exception {
                ImageBuffer out = ImageProcessor.apply(previewBuffer, params);
                for (ImageFilter f : activeFilters) {
                    if (isCancelled()) break;
                    f.apply(out);
                }
                return out;
            }
        };

        task.setOnSucceeded(e -> {
            if (task.isCancelled()) return;
            ImageBuffer out = task.getValue();
            Image img = FXImageConverter.toFX(out);
            Platform.runLater(() -> {
                imageView.setImage(img);
                drawHistogram(out);
            });
            currentTask.compareAndSet(task, null);
        });

        task.setOnCancelled(e -> currentTask.compareAndSet(task, null));
        task.setOnFailed(e -> currentTask.compareAndSet(task, null));

        currentTask.set(task);
        Thread t = new Thread(task, "preview-render");
        t.setDaemon(true);
        t.start();
    }
}
