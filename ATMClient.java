import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class ATMClient extends JFrame {
    // 不传命令行参数时连接本机默认端口。
    private static final String DEFAULT_HOST = "127.0.0.1";
    private static final int DEFAULT_PORT = 2525;
    private static final int COURSE_PORT = 721;
    private static final String LOGIN_VIEW = "login";
    private static final String MAIN_VIEW = "main";

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel rootPanel = new JPanel(cardLayout);

    private final JTextField ipField;
    private final JTextField portField;
    private final JTextField userField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private final JCheckBox hidePasswordCheck = new JCheckBox("\u9690\u85cf\u5bc6\u7801", true);

    private final JTextField amountField = new JTextField(12);
    private final JLabel statusLabel = new JLabel("\u8bf7\u8f93\u5165\u670d\u52a1\u5668 IP\u3001\u7aef\u53e3\u3001\u5361\u53f7\u548c\u5bc6\u7801\u540e\u767b\u5f55\u3002");
    private final JTextArea logArea = new JTextArea();

    private Socket socket;
    private BufferedReader reader;
    private PrintWriter writer;
    private boolean loggedIn = false;

    public ATMClient(String serverHost, int serverPort) {
        ipField = new JTextField(serverHost, 18);
        portField = new JTextField(String.valueOf(serverPort), 8);

        setTitle("ATM \u5ba2\u6237\u7aef");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(780, 520));
        setLocationByPlatform(true);

        setupFonts();
        setupComponentSizes();
        setupPasswordVisibility();

        rootPanel.add(createLoginPanel(), LOGIN_VIEW);
        rootPanel.add(createMainPanel(), MAIN_VIEW);
        add(rootPanel);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                closeSocketOnly();
                dispose();
                System.exit(0);
            }
        });

        showLoginView();
        pack();
        setLocationRelativeTo(null);
    }

    public static void main(String[] args) {
        // 支持 java ATMClient [serverIP] [port]，参数会预填到登录界面。
        String serverHost = parseServerHost(args);
        int serverPort = parseServerPort(args);
        SwingUtilities.invokeLater(() -> new ATMClient(serverHost, serverPort).setVisible(true));
    }

    private static String parseServerHost(String[] args) {
        if (args.length >= 1 && !args[0].isBlank()) {
            return args[0];
        }
        return DEFAULT_HOST;
    }

    private static int parseServerPort(String[] args) {
        if (args.length < 2) {
            return DEFAULT_PORT;
        }

        try {
            int port = Integer.parseInt(args[1]);
            if (isValidPort(port)) {
                return port;
            }
            System.err.println("Port must be 721 or in range 1024~65535. Use default port " + DEFAULT_PORT + ".");
        } catch (NumberFormatException e) {
            System.err.println("Invalid port. Use default port " + DEFAULT_PORT + ".");
        }
        return DEFAULT_PORT;
    }

    private static boolean isValidPort(int port) {
        return port == COURSE_PORT || (port >= 1024 && port <= 65535);
    }

    private void setupFonts() {
        Font textFont = new Font("Microsoft YaHei UI", Font.PLAIN, 18);
        Font logFont = new Font("Microsoft YaHei UI", Font.PLAIN, 17);

        ipField.setFont(textFont);
        portField.setFont(textFont);
        userField.setFont(textFont);
        passwordField.setFont(textFont);
        hidePasswordCheck.setFont(textFont);
        amountField.setFont(textFont);
        statusLabel.setFont(textFont);
        logArea.setFont(logFont);

        hidePasswordCheck.setOpaque(false);
    }

    private void setupComponentSizes() {
        ipField.setPreferredSize(new Dimension(360, 34));
        portField.setPreferredSize(new Dimension(160, 34));
        userField.setPreferredSize(new Dimension(240, 34));
        passwordField.setPreferredSize(new Dimension(240, 34));
        amountField.setPreferredSize(new Dimension(140, 34));
    }

    private void setupPasswordVisibility() {
        passwordField.setEchoChar('*');
        hidePasswordCheck.addActionListener(e -> {
            if (hidePasswordCheck.isSelected()) {
                passwordField.setEchoChar('*');
            } else {
                passwordField.setEchoChar((char) 0);
            }
        });
    }

    private JPanel createLoginPanel() {
        // 登录界面负责填写服务器地址、卡号和密码。
        JPanel page = createPagePanel();
        JLabel title = createTitle("ATM \u767b\u5f55");

        JPanel card = createCardPanel();
        GridBagConstraints gbc = baseConstraints();

        addFormRow(card, gbc, 0, "\u670d\u52a1\u5668 IP", ipField);
        addFormRow(card, gbc, 1, "\u7aef\u53e3", portField);
        addFormRow(card, gbc, 2, "\u5361\u53f7 (UserID)", userField);

        JPanel passwordPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        passwordPanel.setOpaque(false);
        passwordPanel.add(passwordField);
        passwordPanel.add(Box.createHorizontalStrut(18));
        passwordPanel.add(hidePasswordCheck);
        addFormRow(card, gbc, 3, "\u5bc6\u7801 (PIN)", passwordPanel);

        JButton loginButton = createPrimaryButton("\u767b\u5f55");
        loginButton.addActionListener(e -> doLogin());

        gbc.gridx = 0;
        gbc.gridy = 4;
        gbc.gridwidth = 2;
        gbc.weightx = 0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.CENTER;
        gbc.insets = new Insets(28, 8, 18, 8);
        loginButton.setPreferredSize(new Dimension(220, 42));
        card.add(loginButton, gbc);

        JPanel statusBar = createStatusBar();

        page.add(title, BorderLayout.NORTH);
        page.add(card, BorderLayout.CENTER);
        page.add(statusBar, BorderLayout.SOUTH);
        return page;
    }

    private JPanel createMainPanel() {
        // 登录成功后进入业务界面，支持余额查询、取款和退卡。
        JPanel page = createPagePanel();
        JLabel title = createTitle("ATM \u4e1a\u52a1\u64cd\u4f5c");

        JPanel card = createCardPanel();
        GridBagConstraints gbc = baseConstraints();

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 1;
        gbc.weightx = 0;
        card.add(createLabel("\u53d6\u6b3e\u91d1\u989d"), gbc);

        gbc.gridx = 1;
        card.add(amountField, gbc);

        JButton balanceButton = createPrimaryButton("\u67e5\u8be2\u4f59\u989d(BALA)");
        balanceButton.addActionListener(e -> doBalance());

        JButton withdrawButton = createPrimaryButton("\u53d6\u6b3e(WDRA)");
        withdrawButton.addActionListener(e -> doWithdraw());

        JButton quitButton = createPrimaryButton("\u9000\u5361(QUIT)");
        quitButton.addActionListener(e -> doQuit());

        gbc.gridx = 2;
        card.add(balanceButton, gbc);

        gbc.gridx = 3;
        card.add(withdrawButton, gbc);

        gbc.gridx = 4;
        card.add(quitButton, gbc);

        JPanel statusBar = createStatusBar();

        JLabel logTitle = createLabel("\u901a\u4fe1\u65e5\u5fd7");
        logTitle.setFont(new Font("Microsoft YaHei UI", Font.BOLD, 18));

        logArea.setEditable(false);
        logArea.setLineWrap(false);
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setPreferredSize(new Dimension(700, 230));
        logScroll.setBorder(BorderFactory.createLineBorder(new Color(194, 206, 220)));

        JPanel logHeader = new JPanel(new BorderLayout());
        logHeader.setOpaque(false);
        logHeader.add(logTitle, BorderLayout.WEST);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setOpaque(false);
        content.add(card, BorderLayout.NORTH);
        content.add(statusBar, BorderLayout.CENTER);
        content.add(logHeader, BorderLayout.WEST);
        content.add(logScroll, BorderLayout.SOUTH);

        page.add(title, BorderLayout.NORTH);
        page.add(content, BorderLayout.CENTER);
        return page;
    }

    private JPanel createPagePanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 18));
        panel.setBorder(new EmptyBorder(24, 32, 28, 32));
        panel.setBackground(new Color(242, 246, 250));
        return panel;
    }

    private JPanel createCardPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(205, 216, 228)),
                new EmptyBorder(26, 28, 26, 28)));
        return panel;
    }

    private JPanel createStatusBar() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(new Color(230, 241, 255));
        panel.setBorder(new EmptyBorder(10, 14, 10, 14));
        statusLabel.setForeground(new Color(28, 96, 166));
        panel.add(statusLabel, BorderLayout.CENTER);
        return panel;
    }

    private JLabel createTitle(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(new Color(28, 96, 166));
        label.setFont(new Font("Microsoft YaHei UI", Font.BOLD, 28));
        return label;
    }

    private JLabel createLabel(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(new Color(30, 41, 59));
        label.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 18));
        return label;
    }

    private JButton createPrimaryButton(String text) {
        JButton button = new JButton(text);
        button.setFont(new Font("Microsoft YaHei UI", Font.BOLD, 18));
        button.setFocusPainted(false);
        return button;
    }

    private GridBagConstraints baseConstraints() {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(10, 12, 10, 12);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;
        return gbc;
    }

    private void addFormRow(JPanel panel, GridBagConstraints gbc, int row, String label, JTextField field) {
        addFormRow(panel, gbc, row, label, (java.awt.Component) field);
    }

    private void addFormRow(JPanel panel, GridBagConstraints gbc, int row, String label, java.awt.Component field) {
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.gridwidth = 1;
        gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(10, 12, 10, 12);
        panel.add(createLabel(label), gbc);

        gbc.gridx = 1;
        gbc.gridwidth = 1;
        gbc.weightx = 0;
        gbc.fill = GridBagConstraints.NONE;
        panel.add(field, gbc);
    }

    private void showLoginView() {
        loggedIn = false;
        cardLayout.show(rootPanel, LOGIN_VIEW);
        setStatus("\u8bf7\u8f93\u5165\u670d\u52a1\u5668 IP\u3001\u7aef\u53e3\u3001\u5361\u53f7\u548c\u5bc6\u7801\u540e\u767b\u5f55\u3002");
    }

    private void showMainView() {
        loggedIn = true;
        cardLayout.show(rootPanel, MAIN_VIEW);
    }

    private void doLogin() {
        // 登录阶段按协议依次发送 HELO 和 PASS。
        String ip = ipField.getText().trim();
        String portText = portField.getText().trim();
        String userid = userField.getText().trim();
        String passwd = new String(passwordField.getPassword());

        if (ip.isEmpty() || portText.isEmpty() || userid.isEmpty() || passwd.isEmpty()) {
            showError("\u8bf7\u586b\u5199\u670d\u52a1\u5668 IP\u3001\u7aef\u53e3\u3001\u5361\u53f7\u548c\u5bc6\u7801\u3002");
            return;
        }

        int port;
        try {
            port = Integer.parseInt(portText);
        } catch (NumberFormatException e) {
            showError("\u7aef\u53e3\u53f7\u65e0\u6548\u3002");
            return;
        }

        if (!isValidPort(port)) {
            showError("\u7aef\u53e3\u53f7\u65e0\u6548\u3002");
            return;
        }

        runNetworkTask(() -> {
            setStatus("\u6b63\u5728\u8fde\u63a5\u670d\u52a1\u5668...");
            closeSocketOnly();

            socket = new Socket(ip, port);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

            clearLog();
            appendLog(">>> \u6210\u529f\u8fde\u63a5\u5230 ATM \u670d\u52a1\u5668 <<<");
            appendLog("ATM -> Server: HELO " + userid);
            sendMsg("HELO " + userid);

            String resp = readLine();
            appendLog("Server -> ATM: " + resp);
            if (!"500 AUTH REQUIRE".equals(resp)) {
                closeConnection();
                setStatus("\u5361\u53f7\u65e0\u6548\uff01");
                showError("\u5361\u53f7\u65e0\u6548\uff01");
                return;
            }

            appendLog("ATM -> Server: PASS " + passwd);
            sendMsg("PASS " + passwd);

            resp = readLine();
            appendLog("Server -> ATM: " + resp);
            if (!"525 OK!".equals(resp)) {
                closeConnection();
                setStatus("\u5bc6\u7801\u9519\u8bef\u6216\u9a8c\u8bc1\u5931\u8d25");
                showError("\u5bc6\u7801\u9519\u8bef\u6216\u9a8c\u8bc1\u5931\u8d25\u3002");
                return;
            }

            SwingUtilities.invokeLater(this::showMainView);
            setStatus(">>> \u767b\u5f55\u6210\u529f! <<<");
            appendLog(">>> \u767b\u5f55\u6210\u529f! <<<");
        });
    }

    private void doBalance() {
        // 查询余额对应协议命令 BALA。
        if (!loggedIn || socket == null) {
            return;
        }

        runNetworkTask(() -> {
            appendLog("ATM -> Server: BALA");
            sendMsg("BALA");
            String resp = readLine();
            appendLog("Server -> ATM: " + resp);

            if (resp.startsWith("AMNT:")) {
                setStatus("-> \u5f53\u524d\u4f59\u989d: " + resp.substring(5) + " \u5143");
            } else {
                setStatus("-> \u67e5\u8be2\u5931\u8d25: " + resp);
            }
        });
    }

    private void doWithdraw() {
        // 取款对应协议命令 WDRA <amount>。
        if (!loggedIn || socket == null) {
            return;
        }

        String amount = amountField.getText().trim();
        if (amount.isEmpty()) {
            showError("\u8bf7\u8f93\u5165\u53d6\u6b3e\u91d1\u989d\u3002");
            return;
        }

        runNetworkTask(() -> {
            appendLog("ATM -> Server: WDRA " + amount);
            sendMsg("WDRA " + amount);
            String resp = readLine();
            appendLog("Server -> ATM: " + resp);

            if ("525 OK!".equals(resp)) {
                setStatus("-> \u53d6\u6b3e\u6210\u529f\uff01\u8bf7\u53d6\u8d70\u60a8\u7684\u73b0\u91d1\u3002");
            } else if ("401 ERROR!".equals(resp)) {
                setStatus("-> \u53d6\u6b3e\u5931\u8d25\uff01\u4f59\u989d\u4e0d\u8db3\u6216\u91d1\u989d\u975e\u6cd5\u3002");
            } else {
                setStatus("-> \u672a\u77e5\u54cd\u5e94: " + resp);
            }
        });
    }

    private void doQuit() {
        // 退卡时发送 QUIT，收到 BYE 后关闭连接并回到登录界面。
        if (loggedIn && socket != null) {
            runNetworkTask(() -> {
                appendLog("ATM -> Server: QUIT");
                sendMsg("QUIT");
                String resp = readLine();
                appendLog("Server -> ATM: " + resp);
                if ("BYE".equals(resp)) {
                    setStatus("-> \u4ea4\u6613\u7ed3\u675f\uff0c\u8bf7\u53d6\u56de\u60a8\u7684\u5361\u7247\u3002\u518d\u89c1\uff01");
                }
                closeConnection();
            });
        } else {
            closeConnection();
        }
    }

    private void runNetworkTask(NetworkRunnable runnable) {
        // 网络读写放到后台线程，避免 Swing 界面卡住。
        Thread thread = new Thread(() -> {
            try {
                runnable.run();
            } catch (IOException e) {
                closeConnection();
                setStatus("\u8fde\u63a5\u5931\u8d25\u6216\u670d\u52a1\u5668\u5df2\u65ad\u5f00\u3002");
                showError("\u8fde\u63a5\u5931\u8d25\u6216\u670d\u52a1\u5668\u5df2\u65ad\u5f00\u3002");
            }
        });
        thread.start();
    }

    private void sendMsg(String msg) {
        writer.println(msg);
    }

    private String readLine() throws IOException {
        String line = reader.readLine();
        return line == null ? "" : line;
    }

    private void closeConnection() {
        closeSocketOnly();
        SwingUtilities.invokeLater(this::showLoginView);
    }

    private void closeSocketOnly() {
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
        socket = null;
        reader = null;
        writer = null;
    }

    private void setStatus(String text) {
        SwingUtilities.invokeLater(() -> statusLabel.setText(text));
    }

    private void appendLog(String line) {
        SwingUtilities.invokeLater(() -> {
            logArea.append(line + System.lineSeparator());
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    private void clearLog() {
        SwingUtilities.invokeLater(() -> logArea.setText(""));
    }

    private void showError(String message) {
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, message, "ATM \u5ba2\u6237\u7aef", JOptionPane.ERROR_MESSAGE));
    }

    @FunctionalInterface
    private interface NetworkRunnable {
        void run() throws IOException;
    }
}
