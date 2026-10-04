FROM mysql:8.0

# Default environment configuration (overrideable via `docker run -e`)
ENV MYSQL_ROOT_PASSWORD=rootpassword \
    MYSQL_DATABASE=sqlai_db \
    MYSQL_USER=sqlai \
    MYSQL_PASSWORD=sqlai

# Copy initialization script with mock schemas & data
COPY docker/init.sql /docker-entrypoint-initdb.d/init.sql

# Expose default MySQL port
EXPOSE 3306
