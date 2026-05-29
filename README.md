# ATM 系统运行说明

## 1. 运行环境

本项目使用 Java Socket 编程实现 ATM 客户端与银行服务器之间的通信。

推荐环境：

- JDK 8 或更高版本
- Windows PowerShell、CMD，或其他可以运行 `javac` 和 `java` 的终端

检查 Java 环境：

```powershell
java -version
javac -version
```

## 2. 项目文件

本项目不要求放在固定路径，测试时，可以把项目放在任意文件夹中，例如桌面、`D:\ATM` 或其他目录。

但以下 4 个文件必须放在同一个目录中：

```text
ATMServer.java
ATMClient.java
users.txt
balances.txt
```

`users.txt` 用于保存用户卡号和密码，每行格式为：

```text
卡号 密码
```

示例：

```text
100001 1234
100002 1111
```

`balances.txt` 用于保存用户卡号和账户余额，每行格式为：

```text
卡号 余额
```

示例：

```text
100001 5000.00
100002 1200.50
```

## 3. 编译程序

打开终端，进入这 4 个文件所在的目录。

例如项目放在 `D:\code\ATM`：

```powershell
cd D:\code\ATM
```

如果项目放在其他路径，把上面的路径改成自己的实际路径即可。

编译服务端和客户端：

```powershell
javac -encoding UTF-8 ATMServer.java ATMClient.java
```

建议编译时加上 `-encoding UTF-8`，这样可以避免中文注释或中文界面文字在不同电脑上编译时出现编码问题。

编译成功后，目录中会生成对应的 `.class` 文件，例如：

```text
ATMServer.class
ATMClient.class
```

如果看到 `ATMClient$1.class`、`ATMServer$Conn.class` 这类带 `$` 的文件，这是 Java 对内部类或匿名类自动生成的正常编译结果，不是错误。

## 4. 运行服务端

先打开第一个终端，进入项目目录，然后运行服务端。

服务端默认监听端口为 `2525`：

```powershell
java ATMServer
```

也可以通过命令行参数指定监听端口：

```powershell
java ATMServer 2526
```

端口号通常应为 `1024~65535`。根据作业要求，程序也允许使用 `0721`，解析后端口号为 `721`：

```powershell
java ATMServer 0721
```

如果端口号非法，程序会自动使用默认端口 `2525`。

## 5. 运行客户端

再打开第二个终端，进入同一个项目目录，然后运行客户端。

使用默认服务器地址 `127.0.0.1:2525`：

```powershell
java ATMClient
```

只指定服务器 IP 地址：

```powershell
java ATMClient 127.0.0.1
```

同时指定服务器 IP 地址和端口号：

```powershell
java ATMClient 127.0.0.1 2526
```

如果服务端使用 `0721` 启动，客户端也需要连接同一个端口：

```powershell
java ATMClient 127.0.0.1 0721
```

客户端启动后会显示图形界面，并自动填入服务器 IP 和端口。用户可以在界面中输入卡号和密码进行登录。

如果客户端和服务端在同一台电脑上测试，服务器 IP 使用 `127.0.0.1` 即可。

如果客户端和服务端在不同电脑上测试，需要把客户端中的服务器 IP 改成服务端电脑的局域网 IP，并确保两台电脑网络互通、防火墙没有阻止该端口。

## 6. 测试账号

```text
卡号      密码
100001    1234
100002    1111
```

## 7. 基本操作流程

1. 先启动服务端 `ATMServer`。
2. 再启动客户端 `ATMClient`。
3. 在客户端中确认服务器 IP 和端口。
4. 输入卡号，例如 `100001`。
5. 输入密码，例如 `1234`。
6. 登录成功后，可以进行以下操作：
   - 查询余额：客户端向服务器发送 `BALA`
   - 取款：客户端向服务器发送 `WDRA <金额>`
   - 退出：客户端向服务器发送 `QUIT`

## 8. 通信协议

客户端发送给服务器的报文：

```text
HELO <userid>
PASS <passwd>
BALA
WDRA <amount>
QUIT
```

服务器返回给客户端的报文：

```text
500 AUTH REQUIRE
525 OK!
401 ERROR!
AMNT:<amount>
BYE
```

报文说明：

- `HELO <userid>`：客户端发送卡号，请求开始认证。
- `PASS <passwd>`：客户端发送密码。
- `BALA`：查询当前账户余额。
- `WDRA <amount>`：支取指定金额。
- `QUIT`：结束会话并退出。
- `500 AUTH REQUIRE`：服务器要求客户端继续发送密码。
- `525 OK!`：操作成功。
- `401 ERROR!`：操作失败，例如密码错误、余额不足或非法操作。
- `AMNT:<amount>`：返回当前余额。
- `BYE`：服务器确认会话结束。

## 9. 注意事项

- `users.txt` 和 `balances.txt` 必须与 Java 源文件放在同一目录下。
- 运行服务端时，也应该在该目录下执行 `java ATMServer`，否则服务端可能找不到 `users.txt` 和 `balances.txt`。
- 如果默认端口 `2525` 被占用，可以使用其他端口启动服务端，例如 `2526` 或 `0721`。
- 客户端连接的端口必须与服务端监听的端口一致。
- 取款成功后，服务端会立即更新内存余额，并重写 `balances.txt` 文件，实现数据持久化。
- 客户端发送 `QUIT` 后会关闭当前连接。
- 如果 Windows 终端中服务端日志出现中文乱码，可以先执行：

```powershell
chcp 65001
```

然后重新运行服务端。GUI 客户端界面一般不会受终端编码影响。
