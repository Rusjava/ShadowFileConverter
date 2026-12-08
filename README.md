# ShadowFileConverter

A JavaFX desktop application that converts between binary
[SHADOW](https://github.com/john-barton/shadow3) ray files, SHADOW4 HDF5 ray
files, and plain text ray files. It can also select a range of columns when
converting to text, and run a Python script on every ray.

## Requirements

* JDK 26 or newer to run the application. JDK 26 is recommended because
  [GraalPy](https://www.graalvm.org/python/) provides an optimised runtime for
  JDK 25 and 26.
* The JavaFX runtime (JavaFX 26.0.2) is downloaded by Maven and copied into
  `target/lib/`; no separate JavaFX installation is required.
* The HDF5 native runtime (Bytedeco HDF5 1.14.3) is also copied into
  `target/lib/`, so SHADOW4 support needs no separate HDF5 installation.
* No separate Maven installation is required: the project ships the Maven
  Wrapper (`mvnw` / `mvnw.cmd`).

The application is built with `--release 26`, so the produced JAR also runs on
JDK 27 and newer. On those versions GraalPy automatically falls back to its
interpreter, which is slower but fully functional.

## Build and test

```sh
./mvnw clean package
./mvnw test
```

On Windows use `mvnw.cmd` instead of `./mvnw`.

The build writes `target/ShadowFileConverter-4.1.0.jar` and copies the runtime
dependencies, including JavaFX and HDF5, into `target/lib/`.

## Run

```sh
java -jar target/ShadowFileConverter-4.1.0.jar
```

Run the command from the project directory (or keep the JAR next to its `lib/`
directory) so that the class path stored in the JAR manifest can be resolved.
The manifest points at `Launcher`, which starts the JavaFX application without
requiring a module path.

## Usage

1. Select the conversion direction in the drop-down list:
   * **Shadow3 binary -> text** — read a binary SHADOW3 ray file and write a
     text file.
   * **Text -> Shadow3 binary** — read a text ray file and write a binary
     SHADOW3 file.
   * **Shadow4 HDF5 -> text** — read a SHADOW4 HDF5 ray set and write a text
     file.
   * **Text -> Shadow4 HDF5** — read a text ray set with exactly 18 columns and
     write a SHADOW4 HDF5 file.
2. Press **Start** and choose the source and destination files. The progress bar
   shows the conversion progress; press **Stop** to cancel. Cancelling or
   failing leaves the destination file untouched.
3. Use **Options -> Parameters...** to set the maximum number of rays and, when
   converting to text, the first and last columns to export.
4. Use **Options -> Script...** to edit the optional Python 3 script.
5. Use **Help -> Help topics...** for the built-in help. The help window is a
   separate window with a section list, Previous/Next navigation, and
   full-text search.

## Python scripting

The script editor is available under **Options -> Script...**. The script is
executed once for every ray during conversion. Leave the editor empty to
disable scripting; the Python engine is only started when a script is present.

The current ray is exposed to the script as the Java `double[]` named `ray`. It
contains all columns of the ray, and modifications are written to the output:

```python
# Double the first column of every ray
ray[0] = ray[0] * 2.0
```

If the script raises an error, the error is reported once with its source
location when available, and the conversion stops.

## File formats

* **Text** — the first line contains the number of columns and the number of
  rays, separated by a space. Every following line contains one ray with one
  value per column. Files are written as UTF-8, and values are written with
  `Double.toString`, which is locale-independent and round-trips every finite
  `double` exactly.
* **Binary** — Fortran 77 unformatted records. The header holds a marker,
  column count, ray count and flags; every ray is stored as little-endian
  IEEE-754 doubles framed by record markers.
* **SHADOW4 HDF5** — an HDF5 file with a `run001/begin` group containing 18
  one-dimensional `float64` datasets. The dataset names follow
  `S4Beam.column_short_names_with_column_number()`, from `" 1: X"` to
  `"18: Ezₚ"`. Text-to-HDF5 conversion requires exactly 18 columns. Files
  written this way can be read by
  `shadow4.beam.s4_beam.S4Beam.load_h5`.

## Implementation

* `ShadowFileConverterApp` contains the JavaFX window and dialogs.
* `ConversionTask` runs a conversion on a background thread and reports
  progress through the JavaFX task API.
* `RayFile`, `RayFiles`, and `ConversionDirection` select the reader/writer for
  a conversion direction.
* `ShadowFiles` contains the text and SHADOW3 binary format logic and is
  independent of the UI toolkit.
* `Shadow4File` reads and writes SHADOW4 HDF5 files through the Bytedeco HDF5
  bindings.
* `HelpViewer` is the Swing help window. It is opened on the Swing event thread
  and runs separately from the JavaFX main window.
* `Launcher` is the JVM entry point used by the executable JAR.

## License

This project is distributed under the GNU General Public License, version 3 or
later. See [LICENSE.md](LICENSE.md).
