dockerfile是用来构建docker镜像的
docker-compose是用来一个命令启动多个镜像容器，可以直接规定环境变量，映射端口，挂载本地文件等


docker images
docker system df
docker push 镜像
docker pull
docker tag <> <>
docker rmi -f 镜像
docker rm -f 容器
docker system prune
docker compose up -d --build
docker compose down
docker ps
docker run -d --name <name>  --network app-network --restart always -p 端口映射  --env-file 环境文佳 image
docker build --platform <> -t 镜像名字 .
$env:DOCKER_BUILDKIT='0'
docker logs backend
docker network create app-network
# 启动后端 + 挂载.env文件 + 连接MySQL

docker run -d --name mysql --network app-network --restart always  -e MYSQL_ROOT_PASSWORD=123456   -e MYSQL_DATABASE=lifehub   -p 3307:3306 swr.cn-north-4.myhuaweicloud.com/oa-thebreeze/mysql:8.0

docker run -d --name backend --network app-network --restart always  -p 8000:8000   --env-file .env    swr.cn-north-4.myhuaweicloud.com/oa-thebreeze/lifehub-backend:v2compat

前端的IP地址记得修改
