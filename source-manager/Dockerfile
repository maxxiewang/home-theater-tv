FROM python:3.12-slim
WORKDIR /app
COPY server.py archive_catalog.py commons_catalog.py commons_films.json recommendations.py index.html ./
RUN mkdir -p /data /media && chown 1000:1000 /data
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 PORT=8080
USER 1000:1000
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=5s CMD ["python","-c","import urllib.request; urllib.request.urlopen('http://127.0.0.1:8080/health',timeout=2).close()"]
CMD ["python","server.py"]
