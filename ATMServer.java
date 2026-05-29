import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;

public class ATMServer {
    private static final int DEFAULT_PORT = 2525;
    private static final int COURSE_PORT = 721;

    // 用户口令和账户余额启动时从文本文件读入，运行期间保存在内存中。
    private static final Map<String, String> users = new LinkedHashMap<>();
    private static final Map<String, Double> balances = new LinkedHashMap<>();

    // 多个客户端可能同时取款，读写余额和保存文件时需要加锁。
    private static final Object dataLock = new Object();
    private static final DecimalFormat MONEY_FORMAT =
            new DecimalFormat("0.00", DecimalFormatSymbols.getInstance(Locale.US));

    // 每个连接独立维护会话状态：2=初始状态，1=等待密码，0=已登录。
    private static class Conn {
        int status = 2;
        String uid = "000000";
    }

    public static void main(String[] args) {
        loadUsers("users.txt");
        loadBalances("balances.txt");

        int port = parsePort(args);

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("服务器启动成功，等待客户端连接...");

            while (true) {
                Socket socket = serverSocket.accept();
                Thread clientThread = new Thread(() -> handleClient(socket));
                clientThread.start();
            }
        } catch (IOException e) {
            System.err.println("服务器启动失败: " + e.getMessage());
        }
    }

    private static int parsePort(String[] args) {
        // 支持 java ATMServer [port]，参数非法时回退到默认端口。
        if (args.length == 0) {
            return DEFAULT_PORT;
        }

        try {
            int port = Integer.parseInt(args[0]);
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

    private static void loadUsers(String filename) {
        // users.txt 每行格式：卡号 密码。
        Path path = Path.of(filename);
        if (!Files.exists(path)) {
            return;
        }

        try (Scanner scanner = new Scanner(path, StandardCharsets.UTF_8)) {
            while (scanner.hasNext()) {
                String uid = scanner.next();
                if (!scanner.hasNext()) {
                    break;
                }
                String pwd = scanner.next();
                users.put(uid, pwd);
            }
        } catch (IOException e) {
            System.err.println("读取 users.txt 失败: " + e.getMessage());
        }
    }

    private static void loadBalances(String filename) {
        // balances.txt 每行格式：卡号 余额。
        Path path = Path.of(filename);
        if (!Files.exists(path)) {
            return;
        }

        try (Scanner scanner = new Scanner(path, StandardCharsets.UTF_8)) {
            while (scanner.hasNext()) {
                String uid = scanner.next();
                if (!scanner.hasNextDouble()) {
                    break;
                }
                double balance = scanner.nextDouble();
                balances.put(uid, balance);
            }
        } catch (IOException e) {
            System.err.println("读取 balances.txt 失败: " + e.getMessage());
        }
    }

    private static void saveBalances() {
        // 取款成功后重写余额文件，保证下次启动仍能看到最新余额。
        try (BufferedWriter writer = Files.newBufferedWriter(Path.of("balances.txt"), StandardCharsets.UTF_8)) {
            for (Map.Entry<String, Double> entry : balances.entrySet()) {
                writer.write(entry.getKey() + " " + MONEY_FORMAT.format(entry.getValue()));
                writer.newLine();
            }
        } catch (IOException e) {
            System.err.println("Failed to open balances.txt for writing!");
        }
    }

    private static void handleClient(Socket socket) {
        System.out.println("收到新连接");
        Conn conn = new Conn();

        // 一个客户端连接由一个线程处理，按行读取并回复协议报文。
        try (
                Socket clientSocket = socket;
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(clientSocket.getInputStream(), StandardCharsets.UTF_8));
                PrintWriter writer = new PrintWriter(
                        new OutputStreamWriter(clientSocket.getOutputStream(), StandardCharsets.UTF_8), true)
        ) {
            while (true) {
                String line = reader.readLine();
                if (line == null) {
                    System.err.println("发生错误");
                    break;
                }
                if (line.isEmpty()) {
                    continue;
                }

                int result = handleRequest(conn, line, writer);
                if (result == 0) {
                    continue;
                }
                break;
            }
        } catch (IOException e) {
            System.err.println("发生错误");
        }

        System.out.println("有连接退出");
    }

    private static int handleRequest(Conn conn, String line, PrintWriter writer) {
        // 根据报文前四个字符识别命令：HELO/PASS/BALA/WDRA/QUIT。
        String head = line.length() >= 4 ? line.substring(0, 4) : line;
        System.out.println("[ Request  ] head: " + head + " | content: [" + line + "]");

        if ("HELO".equals(head)) {
            if (line.length() <= 5) {
                sendResp(writer, "401 ERROR!");
                return 0;
            }

            String uid = line.substring(5);
            synchronized (dataLock) {
                if (users.containsKey(uid)) {
                    conn.status = 1;
                    conn.uid = uid;
                    sendResp(writer, "500 AUTH REQUIRE");
                    return 0;
                }
            }
            sendResp(writer, "401 ERROR!");
            return 0;
        }

        if ("PASS".equals(head)) {
            if (line.length() <= 5) {
                sendResp(writer, "401 ERROR!");
                return 0;
            }

            String passwd = line.substring(5);
            synchronized (dataLock) {
                if (conn.status == 1 && passwd.equals(users.get(conn.uid))) {
                    conn.status = 0;
                    sendResp(writer, "525 OK!");
                    return 0;
                }
            }
            sendResp(writer, "401 ERROR!");
            return 0;
        }

        if ("BALA".equals(head)) {
            synchronized (dataLock) {
                if (conn.status != 0) {
                    sendResp(writer, "401 ERROR!");
                    return 0;
                }
                double amount = balances.getOrDefault(conn.uid, 0.0);
                sendResp(writer, "AMNT:" + MONEY_FORMAT.format(amount));
            }
            return 0;
        }

        if ("WDRA".equals(head)) {
            if (line.length() <= 5) {
                sendResp(writer, "401 ERROR!");
                return 0;
            }

            String amtStr = line.substring(5);
            try {
                double withdrawAmt = Double.parseDouble(amtStr);
                synchronized (dataLock) {
                    double currentBalance = balances.getOrDefault(conn.uid, 0.0);
                    if (conn.status == 0 && withdrawAmt > 0 && currentBalance >= withdrawAmt) {
                        balances.put(conn.uid, currentBalance - withdrawAmt);
                        saveBalances();
                        sendResp(writer, "525 OK!");
                        return 0;
                    }
                }
            } catch (NumberFormatException ignored) {
            }

            sendResp(writer, "401 ERROR!");
            return 0;
        }

        if ("QUIT".equals(head)) {
            sendResp(writer, "BYE");
            return 1;
        }

        sendResp(writer, "401 ERROR!");
        return 0;
    }

    private static void sendResp(PrintWriter writer, String message) {
        System.out.println("[ Response ] -> " + message);
        writer.println(message);
    }
}
