package owltech;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

/**
 * FileOperations - OS Abstraction Layer
 *
 * This class separates all file system interactions from the GUI.
 * Every method maps directly to underlying OS system calls:
 *   createFile()   -> open() / write() / close()
 *   readFile()     -> open() / read() / close()
 *   updateFile()   -> open() (write mode) / write() / close()
 *   deleteFile()   -> unlink()
 *   createDir()    -> mkdir()
 *   deleteDir()    -> rmdir() (recursive)
 *   listDirectory()-> opendir() / readdir()
 *   getMetadata()  -> stat()
 *   renameEntry()  -> rename()
 */
public class FileOperations {

    /** Maximum size of a file we will load into the editor (10 MB). */
    private static final long MAX_DISPLAY_BYTES = 10L * 1024 * 1024;

    // ─────────────────────────────────────────────
    //  CREATE
    // ─────────────────────────────────────────────

    /**
     * Creates a new file with the given content.
     * OS path: open() with O_CREAT | O_WRONLY -> write() -> close()
     *
     * @param path    absolute path to the new file
     * @param content initial text content (UTF-8)
     * @throws FileSystemException with a user-friendly message on failure
     */
    public void createFile(Path path, String content) throws FileSystemException {
        validateName(path);

        if (Files.exists(path)) {
            throw new FileSystemException("A file or directory named '" + path.getFileName() + "' already exists.");
        }

        Path parent = path.getParent();
        if (parent != null && !Files.isWritable(parent)) {
            throw new FileSystemException("Permission denied: Cannot create files in '" + parent.getFileName() + "'.");
        }

        try {
            // Files.write internally calls open(), write(), close()
            Files.write(path, content.getBytes(StandardCharsets.UTF_8),
                        StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (FileAlreadyExistsException e) {
            throw new FileSystemException("A file named '" + path.getFileName() + "' already exists.");
        } catch (AccessDeniedException e) {
            throw new FileSystemException("Permission denied: Cannot create file in this directory.");
        } catch (InvalidPathException e) {
            throw new FileSystemException("Invalid file name: contains illegal characters.");
        } catch (IOException e) {
            throw new FileSystemException("Error creating file: " + friendlyIo(e));
        }
    }

    /**
     * Creates a new directory.
     * OS path: mkdir()
     */
    public void createDirectory(Path path) throws FileSystemException {
        validateName(path);

        if (Files.exists(path)) {
            throw new FileSystemException("A file or directory named '" + path.getFileName() + "' already exists.");
        }

        Path parent = path.getParent();
        if (parent != null && !Files.isWritable(parent)) {
            throw new FileSystemException("Permission denied: Cannot create folders in '" + parent.getFileName() + "'.");
        }

        try {
            Files.createDirectory(path);
        } catch (FileAlreadyExistsException e) {
            throw new FileSystemException("A folder named '" + path.getFileName() + "' already exists.");
        } catch (AccessDeniedException e) {
            throw new FileSystemException("Permission denied: Cannot create directory here.");
        } catch (IOException e) {
            throw new FileSystemException("Error creating directory: " + friendlyIo(e));
        }
    }

    // ─────────────────────────────────────────────
    //  READ
    // ─────────────────────────────────────────────

    /**
     * Reads and returns the content of a text file.
     * OS path: open() -> read() -> close()
     * The OS allocates a file descriptor for this operation.
     */
    public String readFile(Path path) throws FileSystemException {
        if (!Files.exists(path)) {
            throw new FileSystemException("File not found: '" + path.getFileName() + "'");
        }
        if (Files.isDirectory(path)) {
            throw new FileSystemException("Cannot read '" + path.getFileName() + "': it is a directory.");
        }
        if (!Files.isReadable(path)) {
            throw new FileSystemException("Permission denied: Cannot read '" + path.getFileName() + "'");
        }

        try {
            // Check file size before reading - warn on large files
            long size = Files.size(path);
            if (size > MAX_DISPLAY_BYTES) {
                throw new FileSystemException("File is too large to display in editor (" + formatSize(size) + "). Open it externally.");
            }
            return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        } catch (FileSystemException e) {
            throw e;
        } catch (AccessDeniedException e) {
            throw new FileSystemException("Permission denied: Cannot read this file.");
        } catch (NoSuchFileException e) {
            throw new FileSystemException("File not found: '" + path.getFileName() + "'");
        } catch (IOException e) {
            throw new FileSystemException("Error reading file: " + friendlyIo(e));
        }
    }

    /**
     * Lists the contents of a directory.
     * OS path: opendir() / readdir()
     */
    public List<Path> listDirectory(Path dir) throws FileSystemException {
        if (!Files.exists(dir)) {
            throw new FileSystemException("Directory not found: '" + dir + "'");
        }
        if (!Files.isDirectory(dir)) {
            throw new FileSystemException("Not a directory: '" + dir.getFileName() + "'");
        }
        if (!Files.isReadable(dir)) {
            throw new FileSystemException("Permission denied: Cannot list this directory.");
        }

        List<Path> entries = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path entry : stream) {
                entries.add(entry);
            }
        } catch (NotDirectoryException e) {
            throw new FileSystemException("Cannot perform this operation: not a directory.");
        } catch (AccessDeniedException e) {
            throw new FileSystemException("Permission denied: Cannot access this directory.");
        } catch (IOException e) {
            throw new FileSystemException("Error listing directory: " + friendlyIo(e));
        }

        // Sort: directories first, then files, both alphabetically (case-insensitive)
        entries.sort((a, b) -> {
            boolean aDir = Files.isDirectory(a);
            boolean bDir = Files.isDirectory(b);
            if (aDir && !bDir) return -1;
            if (!aDir && bDir) return 1;
            return a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString());
        });

        return entries;
    }

    /**
     * Retrieves file metadata from the inode via stat().
     * Returns a FileInfo record with size, permissions, timestamps.
     */
    public FileInfo getMetadata(Path path) throws FileSystemException {
        if (!Files.exists(path)) {
            throw new FileSystemException("File not found.");
        }

        try {
            // stat() system call - retrieves inode metadata
            BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class);
            boolean readable  = Files.isReadable(path);
            boolean writable  = Files.isWritable(path);
            boolean directory = Files.isDirectory(path);

            return new FileInfo(
                path.getFileName() == null ? path.toString() : path.getFileName().toString(),
                path.toAbsolutePath().toString(),
                attrs.size(),
                attrs.lastModifiedTime().toString(),
                attrs.creationTime().toString(),
                attrs.lastAccessTime().toString(),
                readable,
                writable,
                directory
            );
        } catch (IOException e) {
            throw new FileSystemException("Error retrieving file metadata: " + friendlyIo(e));
        }
    }

    // ─────────────────────────────────────────────
    //  UPDATE
    // ─────────────────────────────────────────────

    /**
     * Overwrites a file's content with new content.
     * OS path: open() with O_WRONLY | O_TRUNC -> write() -> close()
     * Uses a temp file + atomic rename to prevent data loss on failure.
     */
    public void updateFile(Path path, String newContent) throws FileSystemException {
        if (!Files.exists(path)) {
            throw new FileSystemException("File not found: '" + path.getFileName() + "'");
        }
        if (Files.isDirectory(path)) {
            throw new FileSystemException("Cannot save: '" + path.getFileName() + "' is a directory.");
        }
        if (!Files.isWritable(path)) {
            throw new FileSystemException("Permission denied: '" + path.getFileName() + "' is read-only.");
        }

        // Atomic write: write to temp file, then rename (rename() is atomic on POSIX)
        Path tempPath = path.resolveSibling(path.getFileName() + ".owltech.tmp");
        try {
            Files.write(tempPath, newContent.getBytes(StandardCharsets.UTF_8),
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            try {
                // rename() is atomic - prevents partial writes from corrupting the original
                Files.move(tempPath, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                // Fall back to non-atomic move (e.g. across filesystems / on some Windows configs)
                Files.move(tempPath, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (AccessDeniedException e) {
            cleanup(tempPath);
            throw new FileSystemException("Permission denied: Cannot write to this file.");
        } catch (IOException e) {
            cleanup(tempPath);
            throw new FileSystemException("Error saving file: " + friendlyIo(e));
        }
    }

    /**
     * Renames a file or directory.
     * OS path: rename() - atomic on POSIX/NTFS
     */
    public Path renameEntry(Path oldPath, String newName) throws FileSystemException {
        if (!Files.exists(oldPath)) {
            throw new FileSystemException("File not found: '" + oldPath.getFileName() + "'");
        }

        if (newName == null || newName.trim().isEmpty()) {
            throw new FileSystemException("New name cannot be empty.");
        }

        String trimmed = newName.trim();

        // Validate the new name for illegal characters / separators
        if (trimmed.contains("/") || trimmed.contains("\\") || trimmed.contains("\0")) {
            throw new FileSystemException("Invalid name: contains illegal characters (/ \\ or null).");
        }
        if (trimmed.equals(".") || trimmed.equals("..")) {
            throw new FileSystemException("Invalid name: '.' and '..' are reserved.");
        }

        Path newPath = oldPath.resolveSibling(trimmed);

        // No-op rename
        if (newPath.equals(oldPath)) {
            return oldPath;
        }

        if (Files.exists(newPath)) {
            throw new FileSystemException("A file or directory named '" + trimmed + "' already exists.");
        }

        try {
            // rename() system call - atomic on most file systems
            Files.move(oldPath, newPath, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            // Fall back to non-atomic move if filesystem doesn't support it
            try {
                Files.move(oldPath, newPath);
            } catch (IOException ex) {
                throw new FileSystemException("Error renaming: " + friendlyIo(ex));
            }
        } catch (AccessDeniedException e) {
            throw new FileSystemException("Permission denied: Cannot rename this item.");
        } catch (IOException e) {
            throw new FileSystemException("Error renaming: " + friendlyIo(e));
        }
        return newPath;
    }

    // ─────────────────────────────────────────────
    //  DELETE
    // ─────────────────────────────────────────────

    /**
     * Deletes a file.
     * OS path: unlink() - decrements inode reference count; inode freed when count hits 0
     */
    public void deleteFile(Path path) throws FileSystemException {
        if (!Files.exists(path)) {
            throw new FileSystemException("File not found: '" + path.getFileName() + "'");
        }
        if (Files.isDirectory(path)) {
            throw new FileSystemException("Use 'Delete Directory' to remove directories.");
        }

        try {
            Files.delete(path);
        } catch (NoSuchFileException e) {
            throw new FileSystemException("File not found: '" + path.getFileName() + "'");
        } catch (AccessDeniedException e) {
            throw new FileSystemException("Permission denied: Cannot delete '" + path.getFileName() + "'");
        } catch (IOException e) {
            throw new FileSystemException("Error deleting file: " + friendlyIo(e));
        }
    }

    /**
     * Recursively deletes a directory and all its contents.
     * OS path: recursive unlink() + rmdir()
     */
    public void deleteDirectory(Path dir) throws FileSystemException {
        if (!Files.exists(dir)) {
            throw new FileSystemException("Directory not found: '" + dir.getFileName() + "'");
        }
        if (!Files.isDirectory(dir)) {
            throw new FileSystemException("Not a directory: '" + dir.getFileName() + "'");
        }

        try {
            // Walk file tree bottom-up: delete files first, then dirs
            Files.walkFileTree(dir, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.delete(file); // unlink()
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path d, IOException exc) throws IOException {
                    if (exc != null) throw exc;
                    Files.delete(d); // rmdir()
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) throws IOException {
                    throw exc; // Propagate permission errors
                }
            });
        } catch (AccessDeniedException e) {
            throw new FileSystemException("Permission denied: Cannot delete one or more items in '" + dir.getFileName() + "'");
        } catch (DirectoryNotEmptyException e) {
            throw new FileSystemException("Directory is not empty and could not be fully deleted.");
        } catch (IOException e) {
            throw new FileSystemException("Error deleting directory: " + friendlyIo(e));
        }
    }

    // ─────────────────────────────────────────────
    //  HELPERS
    // ─────────────────────────────────────────────

    /** Formats a byte count into a human-readable string */
    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024));
        return String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024));
    }

    /**
     * Validate that a target path has a usable filename and no path traversal.
     * Throws if the new entry's name is empty, contains separators, or is reserved.
     */
    private static void validateName(Path path) throws FileSystemException {
        Path name = path.getFileName();
        if (name == null) {
            throw new FileSystemException("Invalid name: missing file name.");
        }
        String s = name.toString();
        if (s.isEmpty()) {
            throw new FileSystemException("Name cannot be empty.");
        }
        if (s.equals(".") || s.equals("..")) {
            throw new FileSystemException("Invalid name: '.' and '..' are reserved.");
        }
        if (s.contains("\0")) {
            throw new FileSystemException("Invalid name: contains a null character.");
        }
    }

    /** Best-effort temp file cleanup (used after a failed atomic save). */
    private static void cleanup(Path tempPath) {
        try { Files.deleteIfExists(tempPath); } catch (IOException ignored) { /* nothing useful to do */ }
    }

    /**
     * Translate a raw IOException message into a user-friendly one based on
     * common POSIX error strings the OS reports (Appendix B of the spec).
     * Java's NIO maps EACCES / ENOENT / EEXIST / ENOTDIR to typed exceptions,
     * but ENOSPC / EROFS / EBUSY / EMFILE / EIO surface as plain IOException
     * with the OS message embedded in the text — we recognize them here so
     * the user sees a clear sentence instead of a Java stack message.
     */
    private static String friendlyIo(IOException e) {
        String msg = e.getMessage();
        if (msg == null || msg.isEmpty()) return e.getClass().getSimpleName();
        String lower = msg.toLowerCase();
        if (lower.contains("no space left"))
            return "Not enough disk space available.";
        if (lower.contains("read-only file system") || lower.contains("read only file system"))
            return "Cannot modify files on a read-only volume.";
        if (lower.contains("too many open files"))
            return "Too many files are open. Close some files and try again.";
        if (lower.contains("being used by another process")
                || lower.contains("resource busy")
                || lower.contains("text file busy"))
            return "The file is in use by another program. Close it and try again.";
        if (lower.contains("input/output error"))
            return "I/O error. The drive or network volume may be unavailable.";
        if (lower.contains("file name too long"))
            return "File name is too long for this filesystem.";
        return msg;
    }

    // ─────────────────────────────────────────────
    //  INNER TYPES
    // ─────────────────────────────────────────────

    /**
     * Immutable value object holding inode metadata (from stat() call).
     */
    public static class FileInfo {
        public final String name;
        public final String absolutePath;
        public final long size;
        public final String lastModified;
        public final String created;
        public final String lastAccessed;
        public final boolean readable;
        public final boolean writable;
        public final boolean directory;

        public FileInfo(String name, String absolutePath, long size,
                        String lastModified, String created, String lastAccessed,
                        boolean readable, boolean writable, boolean directory) {
            this.name = name;
            this.absolutePath = absolutePath;
            this.size = size;
            this.lastModified = lastModified;
            this.created = created;
            this.lastAccessed = lastAccessed;
            this.readable = readable;
            this.writable = writable;
            this.directory = directory;
        }
    }

    /**
     * Custom exception that carries user-friendly OS error messages.
     */
    public static class FileSystemException extends Exception {
        public FileSystemException(String message) {
            super(message);
        }
    }
}
