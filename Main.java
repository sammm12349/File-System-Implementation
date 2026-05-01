package owltech;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * OwlTech File System Manager - Entry Point
 * CS 3502: Operating Systems - Project 3
 */
public class Main {
    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // Fall back to default Swing L&F if system L&F unavailable
        }

        SwingUtilities.invokeLater(() -> {
            FileManagerGUI gui = new FileManagerGUI();
            gui.setVisible(true);
        });
    }
}
