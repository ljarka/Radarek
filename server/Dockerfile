# Two images from one file: `slim` (default) and `browser`, which adds Chromium for Wizz Air.
FROM python:3.13-slim AS slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt \
    && useradd --uid 10001 --create-home radarek \
    && install -d -o radarek /data
COPY radarek radarek
ENV PYTHONUNBUFFERED=1
USER radarek
VOLUME /data
EXPOSE 8787
CMD ["python", "-m", "radarek", "serve"]

FROM slim AS browser
USER root
COPY requirements-browser.txt .
ENV PLAYWRIGHT_BROWSERS_PATH=/opt/browsers
RUN pip install --no-cache-dir -r requirements-browser.txt \
    && playwright install --with-deps --only-shell chromium
USER radarek
