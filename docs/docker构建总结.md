# docker是什么
dockerfile是用来构建docker镜像的
dockerfile是什么？制作image的图纸，详细介绍image如何制作

# docker的管理命令
docker system df
docker images
docker ps
docker rmi -f 镜像
docker rm -f 容器
docker system prune (-a)

# image的构建
docker build --platform <> -t 镜像名字 .
linux/amd64

# 容器的运行和管理
## 1.容器的运行
docker run -d --name <name>  --network app-network --restart always -p 端口映射  --env-file 环境文件 -v 文件挂载 image_name
解释：
docker run -d 使用镜像创建并运行容器
-p端口映射，容器的网络与宿主机是隔离的，宿主机port:容器port
-v 挂载卷 宿主文件目录：容器文件目录，绑定挂载
> 关于挂载
docker volume create name
docker run -d -v 挂载卷名字:容器内文件
docker volume inspect name
docker volume list name
docker volume rm name
docker volume prune -a

```bash
# 本项目命令
docker run -d --name mysql --network app-network --restart always  -e MYSQL_ROOT_PASSWORD=123456   -e MYSQL_DATABASE=lifehub   -p 3307:3306 swr.cn-north-4.myhuaweicloud.com/oa-thebreeze/mysql:8.0

docker run -d --name backend --network app-network --restart always  -p 8000:8000   --env-file .env    swr.cn-north-4.myhuaweicloud.com/oa-thebreeze/lifehub-backend:v2compat
```
## 2.容器的调试
docker logs backend -f
docker run -it(进入容器) --rm(停止时删除) --restart always(只用stop就重启) imagename
> 不想创建新容器

docker stop <id> 停止容器
docker start <id> 运行容器
docker inspect <c_id> 容器的参数打印
docker create 只创建不启动
docker exec <c_id/name> linux命令 在容器内部执行命令
docker exec -it <c_id> /bin/sh 进入容器内部可交互


# 镜像的拉取推送

docker push 镜像
docker pull
docker tag <> <>

# docker compose
docker-compose是用来一个命令启动多个镜像容器，可以直接规定环境变量，映射端口，挂载本地文件等
docker compose up -d --build
docker compose down
down/stop/start

多应用使用多容器，但是增加成本,docker compose管理多个容器，列出了多个镜像文件是如何运行和协作的（理解为一堆docker run 命令的组合），同一个compose会自动创建一个子网


# 网络
+ docker network create app-network
+ host网络模式，直接共享宿主机的网络，不需要-p端口映射
+ docker network rm <name>

# docker虚拟文件的压缩
1. 关闭docker服务
2. 进入 diskpart 交互模式：diskpart
3. 选择虚拟磁盘文件（替换路径）
select vdisk file="C:\Users\你的用户名\AppData\Local\Docker\wsl\data\ext4.vhdx"
4. 只读挂载：attach vdisk readonly
5. 压缩（核心步骤，耗时视文件大小而定）:compact vdisk
6. 卸载磁盘：detach vdisk
7. 退出 diskpart：exit
# 其他

$env:DOCKER_BUILDKIT='0'
docker inspect --format '{{.State.Pid}}' 50173cafc6f6
