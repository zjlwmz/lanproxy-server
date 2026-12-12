# LanProxy 服务端

LanProxy 将公网端口转发到客户端所在内网的 TCP 或 UDP 服务。管理界面提供桌面版和移动版，可以配置客户端与隧道、查看端口占用情况，并手动检测 TCP 内网服务。

## Docker 部署

### 1. 下载并解压服务端

从 [GitHub Releases](https://github.com/zjlwmz/lanproxy-server/releases) 下载 `proxy-server-0.1.zip`，然后执行：

```bash
mkdir -p /mnt/lanproxy-server/distribution /mnt/lanproxy-server/config-data
unzip proxy-server-0.1.zip -d /mnt/lanproxy-server/distribution
```

解压后，程序目录为 `/mnt/lanproxy-server/distribution/proxy-server-0.1`。启动容器前，编辑该目录下的 `conf/config.properties`，设置 `config.admin.username` 和 `config.admin.password`。

若调整公网隧道端口，请同时修改 `server.tunnel.port-range`、Docker 的容器端口映射和主机防火墙规则。管理界面的端口网格读取 `server.tunnel.port-range`，发布包默认使用 `9000-9100`。

### 2. 启动容器

```bash
docker run -d \
  --name lanproxy-server \
  -p 14900:14900/udp \
  -p 14900:14900/tcp \
  -p 8090:8090/tcp \
  -p 4900:4900/tcp \
  -p 4993:4993/tcp \
  -p 9000-9100:9000-9100/udp \
  -p 9000-9100:9000-9100/tcp \
  --restart=always \
  -v /mnt/lanproxy-server/distribution/proxy-server-0.1:/opt/lanproxy \
  -v /mnt/lanproxy-server/config-data:/root/.lanproxy \
  openjdk:8 \
  sh -c '
    cd /opt/lanproxy || exit 1
    exec java -Dapp.home=/opt/lanproxy -Djava.awt.headless=true \
      -Djava.net.preferIPv4Stack=true -classpath "conf:lib/*" \
      org.fengfei.lanproxy.server.ProxyServerContainer
  '
```

| 端口 | 用途 |
| --- | --- |
| `8090/tcp` | Web 管理界面 |
| `4900/tcp` | 客户端控制连接 |
| `4993/tcp` | TLS 客户端控制连接，启用 `server.ssl.enable` 后监听 |
| `14900/udp` | 客户端 UDP 数据通道 |
| `14900/tcp` | 原部署命令保留的映射 |
| `9000-9100/tcp`、`9000-9100/udp` | 公网隧道端口范围 |

### 3. 登录并配置隧道

在可信管理网络中访问 `http://服务器地址:8090/`，使用刚设置的管理员账号登录。先在管理界面添加客户端，为客户端填入对应密钥，再配置公网端口、TCP 或 UDP 协议和内网地址。

客户端与隧道配置保存在宿主机的 `/mnt/lanproxy-server/config-data/config.json`。升级或重建容器时，继续挂载该目录。

```bash
docker logs --tail 100 lanproxy-server
```
