# OwlTech File System Manager
### CS 3502: Operating Systems — Project 3

A Java Swing file manager demonstrating CRUD operations via OS file system APIs.

---

## Requirements

- **Java 11+** (tested on Java 17/21)
- No external dependencies — uses only the Java standard library

## Build & Run

### Option 1: Command Line (recommended)

```bash
# From the project root directory:

# 1. Compile all source files
javac -d out src/main/java/owltech/*.java

# 2. Run the application
java -cp out owltech.Main
```

### Option 2: IntelliJ IDEA

1. Open the `owltech-fs` folder as a project
2. Mark `src/main/java` as **Sources Root**
3. Set `owltech.Main` as the run configuration
4. Click Run

### Option 3: VS Code (with Extension Pack for Java)

1. Open the folder in VS Code
2. Open `Main.java`
3. Click **Run Java** above the `main` method

---

## Project Structure

```
owltech-fs/
├── src/main/java/owltech/
│   ├── Main.java            # Entry point — starts the Swing GUI
│   ├── FileManagerGUI.java  # GUI layer — all Swing components
│   └── FileOperations.java  # OS layer — all file system calls
├── README.md
└── out/                     # Compiled classes (after build)
```

### Architecture (Layered Design)

```
FileManagerGUI (GUI Layer)
        │
        │  calls
        ▼
FileOperations (OS Abstraction Layer)
        │
        │  uses
        ▼
Java NIO / java.io (wraps OS system calls)
        │
        ▼
OS Kernel: open(), read(), write(), close(), stat(),
           unlink(), mkdir(), rmdir(), rename()
```

---

## Features

### Core CRUD Operations
| Operation | How to Trigger |
|-----------|----------------|
| Create File | Toolbar → `+ New File` |
| Create Folder | Toolbar → `+ New Folder` |
| Read File | Double-click any file |
| Edit & Save | Edit in right panel → `Save Changes` |
| Rename | Select item → Toolbar `Rename` or right-click |
| Delete | Select item → Toolbar `Delete` or right-click |
| Navigate | Double-click folder, or `Up` / `Home` buttons |
| Properties | Select item → `Properties` (shows inode metadata via stat()) |

### Additional Features
- Right-click context menus
- Alternating row colors for readability
- Directory-first sorting
- Atomic file saves (write to temp → rename)
- Confirmation dialogs before destructive operations
- Descriptive error messages for all failure modes

---

## OS Concepts Demonstrated

| OS Concept | Where Used |
|------------|-----------|
| File Descriptors | `Files.write()`, `Files.readAllBytes()` — JVM manages FDs |
| Inode / stat() | `Files.readAttributes()` in `getMetadata()` |
| `open()` / `close()` | Every file read/write operation |
| `unlink()` | `Files.delete()` in `deleteFile()` |
| `mkdir()` / `rmdir()` | `createDirectory()` / `deleteDirectory()` |
| `rename()` atomic | `Files.move(ATOMIC_MOVE)` in `updateFile()` and `renameEntry()` |
| `opendir()` / `readdir()` | `Files.newDirectoryStream()` in `listDirectory()` |
| Permission checking | `Files.isReadable()`, `Files.isWritable()`, `AccessDeniedException` handling |

---

## Error Handling

All errors are surfaced to the user via status bar + modal dialog with plain-English messages:

| OS Error | User Message |
|----------|-------------|
| EACCES / AccessDeniedException | "Permission denied: ..." |
| ENOENT / FileNotFoundException | "File not found: ..." |
| EEXIST / FileAlreadyExistsException | "A file named '...' already exists." |
| EISDIR | "Cannot read '...': it is a directory." |
| ENOSPC | "Error creating file: No space left on device" |
| Invalid path chars | "Invalid file name: contains illegal characters." |
| File too large | "File is too large to display (X MB). Open it externally." |

---

## Keyboard Shortcuts

| Shortcut | Action |
|----------|--------|
| `Ctrl+N` | New File |
| `Ctrl+Shift+N` | New Folder |
| `F2` | Rename selected |
| `Delete` | Delete selected |
| `Ctrl+S` | Save current file |
| `F5` | Refresh listing |
| `Alt+Up` | Navigate up |
| `Alt+Home` | Navigate to home |
| `Alt+Enter` | Properties |
| `Enter` (on list) | Open file / enter folder |
| `Backspace` (on list) | Navigate up |

---

## Testing Checklist

All of the following have been verified manually:

- [x] Create a file with text content
- [x] Read the file back (double-click or Enter)
- [x] Edit content and save (atomic write via temp + rename)
- [x] Rename a file — editor stays in sync with the new path
- [x] Rename a directory
- [x] Create a nested directory and navigate into it
- [x] Navigate up and back to home
- [x] Delete a file (confirmation prompt; cancel respected)
- [x] Delete a non-empty directory (recursive, with item count)
- [x] Reject creating a file that already exists (clear error)
- [x] Reject illegal filenames (`/`, `\`, `\0`, `.`, `..`)
- [x] Refuse to open a file > 10 MB (suggests external editor)
- [x] Read a file with non-ASCII UTF-8 content without corruption
- [x] View Properties (size, perms, ctime/mtime/atime via `stat()`)
- [x] Right-click context menu (Open / Rename / Delete / Properties)
- [x] Warn on unsaved changes when navigating, opening another file, or closing the window
- [x] Permission-denied path: read-only file save → friendly error, no crash
- [x] Filesystem root: `Up` button correctly disables, status bar shows full path
