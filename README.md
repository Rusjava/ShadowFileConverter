# ShadowFileConverter

A converter between binary [SHADOW](https://github.com/john-barton/shadow3) ray
files and plain text ray files. It can also select a range of columns when
converting from binary to text.

## Requirements

* JDK 26 or newer to run the application. JDK 26 is recommended because
  [GraalPy](https://www.graalvm.org/python/) provides an optimised runtime for
  JDK 25 and 26.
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

The build writes `target/ShadowFileConverter-3.0.0.jar` and copies the runtime
dependencies into `target/lib/`.

## Run

```sh
java -jar target/ShadowFileConverter-3.0.0.jar
```

Run the command from the project directory (or keep the JAR next to its `lib/`
directory) so that the class path stored in the JAR manifest can be resolved.

## Usage

1. Select the conversion direction in the drop-down list:
   * **Binary to text** — read a binary SHADOW ray file and write a text file.
   * **Text to binary** — read a text ray file and write a binary SHADOW file.
2. Press **Start** and choose the source and destination files. The progress bar
   shows the conversion progress; press **Stop** to cancel. Cancelling or
   failing leaves the destination file untouched.
3. Use **Options → Parameters...** to set the maximum number of rays and, for
   binary-to-text conversion, the first and last columns to export.
4. Use **Options → Look&Feel** to switch between the Metal, system and Nimbus
   look and feel.
5. Use **Help → Help topics...** for the built-in help.

## Python scripting

**Options → Script...** opens an editor for a Python 3 script that is executed
once for every ray during conversion. Leave the editor empty to disable
scripting; the Python engine is only started when a script is present.

The current ray is exposed to the script as the Java `double[]` named `ray`. It
contains all columns of the ray, and modifications are written to the output:

```python
# Double the first column of every ray
ray[0] = ray[0] * 2.0
```

If the script raises an error, the error is reported once and the conversion
stops.

## File formats

* **Text** — the first line contains the number of columns and the number of
  rays, separated by a space. Every following line contains one ray with one
  value per column. Files are written as UTF-8, and values are written with
  `Double.toString`, which is locale-independent and round-trips every finite
  `double` exactly.
* **Binary** — Fortran 77 unformatted records. The header holds a marker,
  column count, ray count and flags; every ray is stored as little-endian
  IEEE-754 doubles framed by record markers.

## License

This project is distributed under the GNU General Public License, version 3 or
later. See [LICENSE.md](LICENSE.md).
