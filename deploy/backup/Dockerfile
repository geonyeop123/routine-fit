FROM postgres:17-alpine
COPY --from=rclone/rclone:1.76.0 /usr/local/bin/rclone /usr/local/bin/rclone
COPY --chmod=755 backup.sh restore.sh entrypoint.sh /usr/local/bin/
COPY --chmod=600 crontab /etc/crontabs/root
ENTRYPOINT ["/usr/local/bin/entrypoint.sh"]
