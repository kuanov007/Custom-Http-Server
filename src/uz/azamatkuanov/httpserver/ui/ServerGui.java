package uz.azamatkuanov.httpserver.ui;

import uz.azamatkuanov.httpserver.core.HttpServer;
import uz.azamatkuanov.httpserver.core.ServerConfig;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;

public class ServerGui extends JFrame {

    private final JTextField portField = new JTextField("8080", 6);
    private final JTextField dirField = new JTextField("public", 20);
    private final JButton startButton = new JButton("Start Server");
    private final JButton stopButton = new JButton("Stop Server");
    private final JButton openBrowserButton = new JButton("Open in Browser");
    private final JButton browseButton = new JButton("Browse...");
    private final JButton clearLogsButton = new JButton("Clear Logs");
    private final JLabel statusLabel = new JLabel("Status: STOPPED");
    private final JTextArea logArea = new JTextArea();

    private HttpServer server;
    private Thread serverThread;
    private boolean isRunning = false;

    public ServerGui() {
        super("Custom Java NIO HTTP Server");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(750, 500);
        setLocationRelativeTo(null);

        ServerConfig initialConfig = ServerConfig.load("server.properties");
        portField.setText(String.valueOf(initialConfig.getPort()));
        dirField.setText(initialConfig.getPublicDir());

        initUi();
        redirectSystemOut();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                stopServer();
            }
        });
    }

    private void initUi() {
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel settingsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 5));
        settingsPanel.setBorder(BorderFactory.createTitledBorder("Configuration"));

        settingsPanel.add(new JLabel("Port:"));
        settingsPanel.add(portField);
        settingsPanel.add(new JLabel("Public Dir:"));
        settingsPanel.add(dirField);
        settingsPanel.add(browseButton);

        JPanel controlsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 5));
        stopButton.setEnabled(false);
        openBrowserButton.setEnabled(false);

        statusLabel.setForeground(new Color(180, 40, 40));
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.BOLD));

        controlsPanel.add(startButton);
        controlsPanel.add(stopButton);
        controlsPanel.add(openBrowserButton);
        controlsPanel.add(clearLogsButton);
        controlsPanel.add(Box.createHorizontalStrut(15));
        controlsPanel.add(statusLabel);

        JPanel topContainer = new JPanel(new BorderLayout(5, 5));
        topContainer.add(settingsPanel, BorderLayout.NORTH);
        topContainer.add(controlsPanel, BorderLayout.SOUTH);

        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        logArea.setBackground(new Color(24, 26, 31));
        logArea.setForeground(new Color(215, 220, 228));
        JScrollPane scrollPane = new JScrollPane(logArea);
        scrollPane.setBorder(BorderFactory.createTitledBorder("Server Logs"));

        root.add(topContainer, BorderLayout.NORTH);
        root.add(scrollPane, BorderLayout.CENTER);
        setContentPane(root);

        browseButton.addActionListener(e -> chooseDirectory());
        startButton.addActionListener(e -> startServer());
        stopButton.addActionListener(e -> stopServer());
        openBrowserButton.addActionListener(e -> openInBrowser());
        clearLogsButton.addActionListener(e -> logArea.setText(""));
    }

    private void chooseDirectory() {
        JFileChooser chooser = new JFileChooser(dirField.getText());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File selected = chooser.getSelectedFile();
            dirField.setText(selected.getAbsolutePath());
        }
    }

    private void startServer() {
        if (isRunning) return;

        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
            if (port < 1 || port > 65535) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Iltimos, to'g'ri port kiriting (1 - 65535).",
                    "Xato port", JOptionPane.ERROR_MESSAGE);
            return;
        }

        ServerConfig baseConfig = ServerConfig.load("server.properties");
        server = new HttpServer(baseConfig);

        isRunning = true;
        updateUiState(true);

        serverThread = new Thread(() -> {
            server.start();
            SwingUtilities.invokeLater(() -> {
                isRunning = false;
                updateUiState(false);
            });
        }, "http-server-thread");
        serverThread.start();
    }

    private void stopServer() {
        if (!isRunning || server == null) return;
        server.shutdown();
        isRunning = false;
        updateUiState(false);
    }

    private void openInBrowser() {
        try {
            String url = "http://localhost:" + portField.getText().trim();
            Desktop.getDesktop().browse(new URI(url));
        } catch (Exception ex) {
            System.err.println("Brauzerni ochishda xato: " + ex.getMessage());
        }
    }

    private void updateUiState(boolean running) {
        startButton.setEnabled(!running);
        stopButton.setEnabled(running);
        openBrowserButton.setEnabled(running);
        portField.setEnabled(!running);
        dirField.setEnabled(!running);
        browseButton.setEnabled(!running);

        if (running) {
            statusLabel.setText("Status: RUNNING");
            statusLabel.setForeground(new Color(28, 138, 62));
        } else {
            statusLabel.setText("Status: STOPPED");
            statusLabel.setForeground(new Color(180, 40, 40));
        }
    }

    private void redirectSystemOut() {
        OutputStream out = new OutputStream() {
            private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();

            @Override
            public void write(int b) {
                buffer.write(b);
                if (b == '\n') {
                    String text = buffer.toString(StandardCharsets.UTF_8);
                    buffer.reset();
                    SwingUtilities.invokeLater(() -> {
                        logArea.append(text);
                        logArea.setCaretPosition(logArea.getDocument().getLength());
                    });
                }
            }
        };
        PrintStream printStream = new PrintStream(out, true, StandardCharsets.UTF_8);
        System.setOut(printStream);
        System.setErr(printStream);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            new ServerGui().setVisible(true);
        });
    }
}