package owltech;

import owltech.FileOperations.FileInfo;
import owltech.FileOperations.FileSystemException;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * FileManagerGUI - Main application window.
 *
 * Layout:
 *   ┌──────────────────────────────────────────────┐
 *   │  Toolbar (buttons)                           │
 *   ├──────────────────────────────────────────────┤
 *   │  Path bar (current directory)                │
 *   ├────────────────┬─────────────────────────────┤
 *   │  Directory     │  File content / editor      │
 *   │  list view     │  (right panel)              │
 *   ├────────────────┴─────────────────────────────┤
 *   │  Status bar                                  │
 *   └──────────────────────────────────────────────┘
 */
public class FileManagerGUI extends JFrame {

    // ── OS layer ──────────────────────────────────
    private final FileOperations fileOps = new FileOperations();

    // ── State ─────────────────────────────────────
    private Path currentDirectory;
    private Path selectedPath; // currently selected file/dir in the list
    private Path openFilePath; // the file currently loaded in the editor (may differ from selection)
    private boolean editorDirty = false;

    // ── UI components ─────────────────────────────
    private JLabel pathLabel;
    private DefaultListModel<Path> fileListModel;
    private JList<Path> fileList;
    private JTextArea contentArea;
    private JLabel statusLabel;
    private JLabel editorLabel;
    private JButton saveButton;
    private JButton btnBack;
    private JButton btnRename;
    private JButton btnDelete;
    private JButton btnProps;

    // Colors / fonts
    private static final Color BG_DARK   = new Color(30, 30, 40);
    private static final Color BG_MID    = new Color(44, 44, 58);
    private static final Color BG_LIGHT  = new Color(58, 58, 76);
    private static final Color ACCENT    = new Color(120, 180, 255);
    private static final Color TEXT_MAIN = new Color(220, 225, 240);
    private static final Color TEXT_DIM  = new Color(140, 148, 170);
    private static final Color SUCCESS   = new Color(100, 220, 130);
    private static final Color ERROR     = new Color(255, 110, 110);
    private static final Font  FONT_UI   = new Font("Segoe UI", Font.PLAIN, 13);
    private static final Font  FONT_MONO = new Font("Consolas", Font.PLAIN, 13);
    private static final Font  FONT_HDR  = new Font("Segoe UI", Font.BOLD, 13);

    public FileManagerGUI() {
        super("OwlTech File System Manager — CS 3502");
        currentDirectory = Paths.get(System.getProperty("user.home")).toAbsolutePath();
        initUI();
        installShortcuts();
        installCloseConfirm();
        refreshFileList();
    }

    // ─────────────────────────────────────────────
    //  UI CONSTRUCTION
    // ─────────────────────────────────────────────

    private void initUI() {
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(1100, 680);
        setMinimumSize(new Dimension(820, 520));
        setLocationRelativeTo(null);
        setBackground(BG_DARK);

        JPanel root = new JPanel(new BorderLayout(0, 0));
        root.setBackground(BG_DARK);

        // North: toolbar + path bar stacked
        JPanel north = new JPanel(new BorderLayout());
        north.setBackground(BG_DARK);
        north.add(buildToolbar(), BorderLayout.NORTH);
        north.add(buildPathBar(), BorderLayout.SOUTH);

        root.add(north, BorderLayout.NORTH);
        root.add(buildMainSplit(), BorderLayout.CENTER);
        root.add(buildStatusBar(), BorderLayout.SOUTH);

        setContentPane(root);
    }

    private JPanel buildToolbar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        bar.setBackground(BG_MID);
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BG_LIGHT));

        btnBack = makeButton("⬆ Up", "Navigate to parent directory (Alt+Up)", e -> navigateUp());

        JButton btnHome    = makeButton("⌂ Home",      "Go to home directory (Alt+Home)", e -> navigateHome());
        JButton btnNewFile = makeButton("＋ New File",  "Create a new file (Ctrl+N)",      e -> doCreateFile());
        JButton btnNewDir  = makeButton("＋ New Folder","Create a new directory (Ctrl+Shift+N)", e -> doCreateDirectory());
        btnRename          = makeButton("✏ Rename",    "Rename selected item (F2)",       e -> doRename());
        btnDelete          = makeButton("🗑 Delete",    "Delete selected item (Delete)",   e -> doDelete());
        btnProps           = makeButton("ℹ Properties","Show file metadata (Alt+Enter)",  e -> doShowProperties());
        JButton btnRefresh = makeButton("⟳ Refresh",   "Refresh directory list (F5)",     e -> refreshFileList());

        bar.add(btnBack);
        bar.add(btnHome);
        bar.add(makeSeparator());
        bar.add(btnNewFile);
        bar.add(btnNewDir);
        bar.add(makeSeparator());
        bar.add(btnRename);
        bar.add(btnDelete);
        bar.add(makeSeparator());
        bar.add(btnProps);
        bar.add(btnRefresh);

        return bar;
    }

    private JPanel buildPathBar() {
        JPanel bar = new JPanel(new BorderLayout(8, 0));
        bar.setBackground(BG_MID);
        bar.setBorder(new EmptyBorder(5, 10, 5, 10));

        JLabel lbl = new JLabel("Location:");
        lbl.setForeground(TEXT_DIM);
        lbl.setFont(FONT_HDR);

        pathLabel = new JLabel(currentDirectory.toString());
        pathLabel.setForeground(ACCENT);
        pathLabel.setFont(FONT_UI);
        pathLabel.setToolTipText(currentDirectory.toString());

        bar.add(lbl, BorderLayout.WEST);
        bar.add(pathLabel, BorderLayout.CENTER);
        return bar;
    }

    private JSplitPane buildMainSplit() {
        // ── Left: file list ──────────────────────
        fileListModel = new DefaultListModel<>();
        fileList = new JList<>(fileListModel);
        fileList.setCellRenderer(new FileListRenderer());
        fileList.setBackground(BG_DARK);
        fileList.setForeground(TEXT_MAIN);
        fileList.setFont(FONT_UI);
        fileList.setSelectionBackground(BG_LIGHT);
        fileList.setSelectionForeground(ACCENT);
        fileList.setFixedCellHeight(26);
        fileList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        // Single click: select
        fileList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                selectedPath = fileList.getSelectedValue();
                updateActionButtons();
            }
        });

        // Double click: navigate into directory or open file
        fileList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    Path p = fileList.getSelectedValue();
                    if (p != null) {
                        if (Files.isDirectory(p)) {
                            navigateTo(p);
                        } else {
                            doOpenFile(p);
                        }
                    }
                }
            }

            @Override public void mousePressed(MouseEvent e)  { maybeShowPopup(e); }
            @Override public void mouseReleased(MouseEvent e) { maybeShowPopup(e); }
            private void maybeShowPopup(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    int idx = fileList.locationToIndex(e.getPoint());
                    if (idx >= 0) fileList.setSelectedIndex(idx);
                    buildContextMenu().show(fileList, e.getX(), e.getY());
                }
            }
        });

        // Enter on selection: open / navigate
        fileList.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    Path p = fileList.getSelectedValue();
                    if (p != null) {
                        if (Files.isDirectory(p)) navigateTo(p);
                        else doOpenFile(p);
                    }
                } else if (e.getKeyCode() == KeyEvent.VK_BACK_SPACE) {
                    navigateUp();
                }
            }
        });

        JScrollPane listScroll = new JScrollPane(fileList);
        listScroll.setBackground(BG_DARK);
        listScroll.setBorder(BorderFactory.createEmptyBorder());
        listScroll.getViewport().setBackground(BG_DARK);

        JPanel leftPanel = new JPanel(new BorderLayout());
        leftPanel.setBackground(BG_DARK);
        JLabel filesHeader = new JLabel("  Files & Folders");
        filesHeader.setForeground(TEXT_DIM);
        filesHeader.setFont(FONT_HDR);
        filesHeader.setBorder(new EmptyBorder(4, 4, 4, 4));
        filesHeader.setBackground(BG_MID);
        filesHeader.setOpaque(true);
        leftPanel.add(filesHeader, BorderLayout.NORTH);
        leftPanel.add(listScroll, BorderLayout.CENTER);

        // ── Right: content / editor ──────────────
        contentArea = new JTextArea();
        contentArea.setBackground(new Color(20, 20, 30));
        contentArea.setForeground(TEXT_MAIN);
        contentArea.setFont(FONT_MONO);
        contentArea.setCaretColor(ACCENT);
        contentArea.setLineWrap(true);
        contentArea.setWrapStyleWord(true);
        contentArea.setMargin(new Insets(8, 10, 8, 10));
        contentArea.setText("Double-click a file to open it.\nDouble-click a folder to navigate into it.");
        contentArea.setEditable(false);

        // Track modifications so we can warn about unsaved changes
        contentArea.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e)  { onEdit(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e)  { onEdit(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { /* attribute changes only */ }
            private void onEdit() {
                if (openFilePath != null && contentArea.isEditable() && !editorDirty) {
                    editorDirty = true;
                    refreshEditorLabel();
                }
            }
        });

        saveButton = makeButton("💾 Save Changes", "Save the current file (Ctrl+S)", e -> doSaveFile());
        saveButton.setEnabled(false);

        JScrollPane contentScroll = new JScrollPane(contentArea);
        contentScroll.setBorder(BorderFactory.createEmptyBorder());
        contentScroll.getViewport().setBackground(new Color(20, 20, 30));

        JPanel rightPanel = new JPanel(new BorderLayout());
        rightPanel.setBackground(BG_DARK);

        JPanel editorHeader = new JPanel(new BorderLayout(8, 0));
        editorHeader.setBackground(BG_MID);
        editorHeader.setBorder(new EmptyBorder(4, 8, 4, 8));
        editorLabel = new JLabel("File Content");
        editorLabel.setForeground(TEXT_DIM);
        editorLabel.setFont(FONT_HDR);
        editorHeader.add(editorLabel, BorderLayout.WEST);
        editorHeader.add(saveButton, BorderLayout.EAST);

        rightPanel.add(editorHeader, BorderLayout.NORTH);
        rightPanel.add(contentScroll, BorderLayout.CENTER);

        // ── Split ────────────────────────────────
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        split.setDividerLocation(320);
        split.setDividerSize(3);
        split.setBorder(null);
        split.setBackground(BG_DARK);
        return split;
    }

    private JPanel buildStatusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(BG_MID);
        bar.setBorder(new EmptyBorder(4, 10, 4, 10));

        statusLabel = new JLabel("Ready");
        statusLabel.setForeground(TEXT_DIM);
        statusLabel.setFont(FONT_UI);
        bar.add(statusLabel, BorderLayout.WEST);

        JLabel brand = new JLabel("OwlTech File Systems — CS 3502");
        brand.setForeground(new Color(80, 88, 110));
        brand.setFont(FONT_UI);
        bar.add(brand, BorderLayout.EAST);
        return bar;
    }

    private JPopupMenu buildContextMenu() {
        JPopupMenu menu = new JPopupMenu();
        menu.setBackground(BG_MID);

        boolean hasSelection = selectedPath != null;
        boolean isDir        = hasSelection && Files.isDirectory(selectedPath);

        JMenuItem open = addMenuItem(menu, isDir ? "Open Folder" : "Open",
                e -> { if (selectedPath != null) {
                    if (Files.isDirectory(selectedPath)) navigateTo(selectedPath);
                    else doOpenFile(selectedPath);
                }});
        open.setEnabled(hasSelection);

        JMenuItem rename = addMenuItem(menu, "Rename", e -> doRename());
        rename.setEnabled(hasSelection);

        JMenuItem delete = addMenuItem(menu, "Delete", e -> doDelete());
        delete.setEnabled(hasSelection);

        menu.addSeparator();
        JMenuItem props = addMenuItem(menu, "Properties", e -> doShowProperties());
        props.setEnabled(hasSelection);
        return menu;
    }

    /** Keyboard shortcuts for common operations. */
    private void installShortcuts() {
        JRootPane rp = getRootPane();
        InputMap im = rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = rp.getActionMap();

        bind(im, am, "newFile",    KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK), this::doCreateFile);
        bind(im, am, "newFolder",  KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK), this::doCreateDirectory);
        bind(im, am, "rename",     KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0), this::doRename);
        bind(im, am, "delete",     KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), this::doDelete);
        bind(im, am, "save",       KeyStroke.getKeyStroke(KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK), this::doSaveFile);
        bind(im, am, "refresh",    KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), this::refreshFileList);
        bind(im, am, "props",      KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.ALT_DOWN_MASK), this::doShowProperties);
        bind(im, am, "up",         KeyStroke.getKeyStroke(KeyEvent.VK_UP, InputEvent.ALT_DOWN_MASK), this::navigateUp);
        bind(im, am, "home",       KeyStroke.getKeyStroke(KeyEvent.VK_HOME, InputEvent.ALT_DOWN_MASK), this::navigateHome);
    }

    private static void bind(InputMap im, ActionMap am, String name, KeyStroke ks, Runnable r) {
        im.put(ks, name);
        am.put(name, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { r.run(); }
        });
    }

    /** Confirm before discarding unsaved edits when closing. */
    private void installCloseConfirm() {
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (confirmDiscardUnsaved()) {
                    dispose();
                    System.exit(0);
                }
            }
        });
    }

    // ─────────────────────────────────────────────
    //  CRUD OPERATIONS (called from toolbar/menu)
    // ─────────────────────────────────────────────

    /** CREATE: prompt user for filename + content, then call OS layer */
    private void doCreateFile() {
        String name = promptInput("New File", "Enter file name:", "untitled.txt");
        if (name == null) return;
        if (!isValidLeafName(name)) return;

        String content = promptMultiline("New File Content", "Enter initial content (optional):", "");
        if (content == null) content = "";

        Path newPath = currentDirectory.resolve(name);
        try {
            fileOps.createFile(newPath, content);
            refreshFileList();
            selectInList(newPath);
            setStatus("✔ File created: " + name, SUCCESS);
        } catch (FileSystemException ex) {
            showError(ex.getMessage());
        }
    }

    /** CREATE: prompt user for directory name, then call OS mkdir() */
    private void doCreateDirectory() {
        String name = promptInput("New Folder", "Enter folder name:", "New Folder");
        if (name == null) return;
        if (!isValidLeafName(name)) return;

        Path newPath = currentDirectory.resolve(name);
        try {
            fileOps.createDirectory(newPath);
            refreshFileList();
            selectInList(newPath);
            setStatus("✔ Folder created: " + name, SUCCESS);
        } catch (FileSystemException ex) {
            showError(ex.getMessage());
        }
    }

    /** READ: load file content into the editor panel */
    private void doOpenFile(Path path) {
        if (Files.isDirectory(path)) {
            navigateTo(path);
            return;
        }
        if (!confirmDiscardUnsaved()) return;

        try {
            String content = fileOps.readFile(path);
            openFilePath = path;
            selectedPath = path;
            contentArea.setText(content);
            contentArea.setCaretPosition(0);
            contentArea.setEditable(true);
            editorDirty = false;
            refreshEditorLabel();
            updateActionButtons();
            fileList.repaint(); // refresh the "open" marker in the list
            setStatus("Opened: " + path.getFileName() + "  (" + FileOperations.formatSize(safeSize(path)) + ")", ACCENT);
        } catch (FileSystemException ex) {
            showError(ex.getMessage());
        }
    }

    /** UPDATE: save current editor content back to disk atomically */
    private void doSaveFile() {
        if (openFilePath == null) {
            showError("No file is open. Double-click a file to open it first.");
            return;
        }
        if (!Files.exists(openFilePath)) {
            showError("The file no longer exists on disk: '" + openFilePath.getFileName() + "'");
            closeEditor();
            refreshFileList();
            return;
        }
        try {
            fileOps.updateFile(openFilePath, contentArea.getText());
            editorDirty = false;
            refreshEditorLabel();
            setStatus("✔ Saved: " + openFilePath.getFileName(), SUCCESS);
            refreshFileList();
            selectInList(openFilePath);
        } catch (FileSystemException ex) {
            showError(ex.getMessage());
        }
    }

    /** UPDATE: rename selected file or directory */
    private void doRename() {
        if (selectedPath == null) {
            showError("Select a file or folder to rename.");
            return;
        }
        Path target = selectedPath;
        String oldName = target.getFileName() == null ? target.toString() : target.getFileName().toString();
        String newName = promptInput("Rename", "New name for '" + oldName + "':", oldName);
        if (newName == null) return;
        if (newName.equals(oldName)) {
            setStatus("Name unchanged.", TEXT_DIM);
            return;
        }

        try {
            Path renamed = fileOps.renameEntry(target, newName);
            // If we renamed the file currently open in the editor, update the open path
            if (openFilePath != null && openFilePath.equals(target)) {
                openFilePath = renamed;
                refreshEditorLabel();
            }
            selectedPath = renamed;
            refreshFileList();
            selectInList(renamed);
            setStatus("✔ Renamed to: " + newName, SUCCESS);
        } catch (FileSystemException ex) {
            showError(ex.getMessage());
        }
    }

    /** DELETE: confirmation dialog, then delete file or directory */
    private void doDelete() {
        if (selectedPath == null) {
            showError("Select a file or folder to delete.");
            return;
        }

        boolean isDir = Files.isDirectory(selectedPath);
        String type = isDir ? "folder" : "file";
        StringBuilder msg = new StringBuilder()
                .append("Are you sure you want to permanently delete this ").append(type).append("?\n\n")
                .append(selectedPath.getFileName());

        if (isDir) {
            int childCount = countChildren(selectedPath);
            if (childCount > 0) {
                msg.append("\n\n(Will recursively delete ").append(childCount)
                   .append(" item").append(childCount == 1 ? "" : "s").append(" inside.)");
            } else {
                msg.append("\n\n(This folder is empty.)");
            }
        }

        int choice = JOptionPane.showConfirmDialog(this, msg.toString(), "Confirm Delete",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            setStatus("Delete cancelled.", TEXT_DIM);
            return;
        }

        Path victim = selectedPath;
        try {
            if (isDir) {
                fileOps.deleteDirectory(victim);
            } else {
                fileOps.deleteFile(victim);
            }
            // Clear editor if the deleted file was the one open
            if (openFilePath != null && (openFilePath.equals(victim) || openFilePath.startsWith(victim))) {
                closeEditor();
            }
            selectedPath = null;
            refreshFileList();
            setStatus("✔ Deleted " + type + ": " + victim.getFileName(), SUCCESS);
        } catch (FileSystemException ex) {
            showError(ex.getMessage());
        }
    }

    /** Show inode metadata (from stat() call) in a dialog */
    private void doShowProperties() {
        if (selectedPath == null) {
            showError("Select a file or folder to view properties.");
            return;
        }

        try {
            FileInfo info = fileOps.getMetadata(selectedPath);
            String details = String.format(
                "Name:          %s%n" +
                "Path:          %s%n" +
                "Type:          %s%n" +
                "Size:          %s%n" +
                "Readable:      %s%n" +
                "Writable:      %s%n" +
                "Created:       %s%n" +
                "Last Modified: %s%n" +
                "Last Accessed: %s",
                info.name,
                info.absolutePath,
                info.directory ? "Directory" : "File",
                FileOperations.formatSize(info.size),
                info.readable ? "Yes" : "No",
                info.writable ? "Yes" : "No",
                info.created,
                info.lastModified,
                info.lastAccessed
            );

            JTextArea ta = new JTextArea(details);
            ta.setFont(FONT_MONO);
            ta.setEditable(false);
            ta.setBackground(BG_MID);
            ta.setForeground(TEXT_MAIN);
            ta.setMargin(new Insets(8, 8, 8, 8));

            JOptionPane.showMessageDialog(this, ta, "Properties: " + info.name,
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (FileSystemException ex) {
            showError(ex.getMessage());
        }
    }

    // ─────────────────────────────────────────────
    //  NAVIGATION
    // ─────────────────────────────────────────────

    private void navigateTo(Path dir) {
        if (!confirmDiscardUnsaved()) return;
        try {
            // Probe readability before switching
            fileOps.listDirectory(dir); // will throw if not accessible
        } catch (FileSystemException ex) {
            showError(ex.getMessage());
            return;
        }
        currentDirectory = dir.toAbsolutePath();
        selectedPath = null;
        closeEditor();
        refreshFileList();
        setStatus("Navigated to: " + currentDirectory, ACCENT);
    }

    private void navigateUp() {
        Path parent = currentDirectory.getParent();
        if (parent != null) {
            navigateTo(parent);
        } else {
            setStatus("Already at filesystem root.", TEXT_DIM);
        }
    }

    private void navigateHome() {
        navigateTo(Paths.get(System.getProperty("user.home")));
    }

    // ─────────────────────────────────────────────
    //  REFRESH / EDITOR HELPERS
    // ─────────────────────────────────────────────

    /** Refreshes the file list from disk (calls opendir/readdir via FileOperations) */
    private void refreshFileList() {
        pathLabel.setText(currentDirectory.toString());
        pathLabel.setToolTipText(currentDirectory.toString());
        fileListModel.clear();

        try {
            List<Path> entries = fileOps.listDirectory(currentDirectory);
            for (Path p : entries) {
                fileListModel.addElement(p);
            }
            String dirName = displayName(currentDirectory);
            setStatus(entries.size() + " item" + (entries.size() == 1 ? "" : "s") + " in " + dirName, TEXT_DIM);
        } catch (FileSystemException ex) {
            showError(ex.getMessage());
        }

        btnBack.setEnabled(currentDirectory.getParent() != null);
        updateActionButtons();
    }

    private void selectInList(Path path) {
        for (int i = 0; i < fileListModel.size(); i++) {
            if (fileListModel.get(i).equals(path)) {
                fileList.setSelectedIndex(i);
                fileList.ensureIndexIsVisible(i);
                return;
            }
        }
    }

    /** Enable/disable toolbar buttons based on current selection. */
    private void updateActionButtons() {
        boolean hasSelection = selectedPath != null;
        btnRename.setEnabled(hasSelection);
        btnDelete.setEnabled(hasSelection);
        btnProps.setEnabled(hasSelection);
        saveButton.setEnabled(openFilePath != null
                              && Files.exists(openFilePath)
                              && !Files.isDirectory(openFilePath)
                              && Files.isWritable(openFilePath));
    }

    private void refreshEditorLabel() {
        if (openFilePath == null) {
            editorLabel.setText("File Content");
        } else {
            String name = openFilePath.getFileName() == null ? openFilePath.toString() : openFilePath.getFileName().toString();
            editorLabel.setText("File Content — " + name + (editorDirty ? "  •  unsaved" : ""));
        }
    }

    private void closeEditor() {
        openFilePath = null;
        editorDirty = false;
        contentArea.setText("Double-click a file to open it.\nDouble-click a folder to navigate into it.");
        contentArea.setEditable(false);
        saveButton.setEnabled(false);
        refreshEditorLabel();
        if (fileList != null) fileList.repaint(); // clear the "open" marker
    }

    /** If the editor has unsaved changes, ask the user before discarding. */
    private boolean confirmDiscardUnsaved() {
        if (!editorDirty || openFilePath == null) return true;
        int choice = JOptionPane.showConfirmDialog(this,
                "'" + openFilePath.getFileName() + "' has unsaved changes.\n\nSave before continuing?",
                "Unsaved Changes",
                JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice == JOptionPane.YES_OPTION) {
            try {
                fileOps.updateFile(openFilePath, contentArea.getText());
                editorDirty = false;
                return true;
            } catch (FileSystemException ex) {
                showError(ex.getMessage());
                return false;
            }
        }
        return choice == JOptionPane.NO_OPTION;
    }

    /** Reject names that contain path separators / null bytes / reserved tokens, with feedback. */
    private boolean isValidLeafName(String name) {
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            showError("Name cannot be empty.");
            return false;
        }
        if (trimmed.contains("/") || trimmed.contains("\\")) {
            showError("Invalid name: must not contain '/' or '\\'.");
            return false;
        }
        if (trimmed.contains("\0")) {
            showError("Invalid name: contains a null character.");
            return false;
        }
        if (trimmed.equals(".") || trimmed.equals("..")) {
            showError("Invalid name: '.' and '..' are reserved.");
            return false;
        }
        return true;
    }

    private static String displayName(Path p) {
        Path name = p.getFileName();
        return name == null ? p.toString() : name.toString();
    }

    private static long safeSize(Path p) {
        try { return Files.size(p); } catch (Exception e) { return 0L; }
    }

    private static int countChildren(Path dir) {
        try (java.nio.file.DirectoryStream<Path> s = Files.newDirectoryStream(dir)) {
            int n = 0;
            for (Path ignored : s) n++;
            return n;
        } catch (Exception e) {
            return -1;
        }
    }

    // ─────────────────────────────────────────────
    //  UI HELPERS
    // ─────────────────────────────────────────────

    private JButton makeButton(String text, String tooltip, ActionListener action) {
        JButton btn = new JButton(text);
        btn.setToolTipText(tooltip);
        btn.setFont(FONT_UI);
        btn.setBackground(BG_LIGHT);
        btn.setForeground(TEXT_MAIN);
        btn.setFocusPainted(false);
        btn.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(80, 80, 100), 1),
            new EmptyBorder(4, 10, 4, 10)
        ));
        btn.addActionListener(action);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        btn.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { if (btn.isEnabled()) btn.setBackground(new Color(70, 70, 90)); }
            @Override public void mouseExited(MouseEvent e)  { btn.setBackground(BG_LIGHT); }
        });
        return btn;
    }

    private JSeparator makeSeparator() {
        JSeparator sep = new JSeparator(SwingConstants.VERTICAL);
        sep.setPreferredSize(new Dimension(1, 24));
        sep.setForeground(BG_LIGHT);
        return sep;
    }

    private JMenuItem addMenuItem(JPopupMenu menu, String label, ActionListener action) {
        JMenuItem item = new JMenuItem(label);
        item.setBackground(BG_MID);
        item.setForeground(TEXT_MAIN);
        item.setFont(FONT_UI);
        item.addActionListener(action);
        menu.add(item);
        return item;
    }

    private String promptInput(String title, String message, String defaultVal) {
        JTextField field = new JTextField(defaultVal);
        field.setBackground(BG_MID);
        field.setForeground(TEXT_MAIN);
        field.setCaretColor(ACCENT);
        field.setFont(FONT_MONO);
        field.selectAll();

        int result = JOptionPane.showConfirmDialog(this,
            new Object[]{message, field}, title,
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (result != JOptionPane.OK_OPTION) return null;
        String text = field.getText().trim();
        return text.isEmpty() ? null : text;
    }

    private String promptMultiline(String title, String message, String defaultVal) {
        JTextArea area = new JTextArea(defaultVal, 8, 40);
        area.setFont(FONT_MONO);
        area.setBackground(BG_MID);
        area.setForeground(TEXT_MAIN);
        area.setCaretColor(ACCENT);
        area.setLineWrap(true);
        JScrollPane scroll = new JScrollPane(area);

        int result = JOptionPane.showConfirmDialog(this,
            new Object[]{message, scroll}, title,
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        return (result == JOptionPane.OK_OPTION) ? area.getText() : null;
    }

    private void setStatus(String msg, Color color) {
        statusLabel.setText(msg);
        statusLabel.setForeground(color);
    }

    private void showError(String msg) {
        setStatus("✘ " + msg, ERROR);
        JOptionPane.showMessageDialog(this, msg, "Error", JOptionPane.ERROR_MESSAGE);
    }

    // ─────────────────────────────────────────────
    //  CUSTOM LIST RENDERER
    // ─────────────────────────────────────────────

    /**
     * Custom renderer: shows folder/file icon and name (not full path).
     * The currently open file is shown with a "●" marker and a brighter color
     * so the user always knows which entry corresponds to the editor contents.
     * Inner (non-static) so it can read the enclosing GUI's openFilePath state.
     */
    private class FileListRenderer extends DefaultListCellRenderer {
        private static final long serialVersionUID = 1L;
        private final Color FG_DIR  = new Color(130, 190, 255);
        private final Color FG_FILE = new Color(210, 215, 230);
        private final Color FG_OPEN = new Color(255, 220, 130);

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value,
                int index, boolean isSelected, boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);

            if (value instanceof Path) {
                Path p = (Path) value;
                boolean isDir  = Files.isDirectory(p);
                boolean isOpen = openFilePath != null && p.equals(openFilePath);
                String  name   = p.getFileName() == null ? p.toString() : p.getFileName().toString();
                String  prefix = isDir ? "📁 " : "📄 ";
                String  marker = isOpen ? "● " : "";
                setText(marker + prefix + name);
                Color fg = isOpen ? FG_OPEN : (isDir ? FG_DIR : FG_FILE);
                setForeground(isSelected ? Color.WHITE : fg);
                setToolTipText(p.toAbsolutePath().toString() + (isOpen ? "  (open in editor)" : ""));
            }

            setBackground(isSelected ? new Color(58, 80, 120) : (index % 2 == 0 ? new Color(30, 30, 40) : new Color(34, 34, 46)));
            setBorder(new EmptyBorder(2, 8, 2, 8));
            return this;
        }
    }
}
