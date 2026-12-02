FROM ghcr.io/astral-sh/uv:0.11.23 AS uv
FROM python:3.12-bookworm
WORKDIR /app
COPY --from=uv /uv /usr/local/bin/uv
ENV UV_LINK_MODE=copy PLAYWRIGHT_BROWSERS_PATH=/opt/playwright PYTHONDONTWRITEBYTECODE=1
COPY pyproject.toml uv.lock ./
RUN --mount=type=cache,target=/root/.cache/uv uv sync --locked --no-dev \
    && .venv/bin/playwright install --only-shell --with-deps chromium \
    && rm -rf /var/lib/apt/lists/* \
    && useradd -m --uid 10002 review \
    && install -d -o review -g review -m 0700 /run/fufulinks-browser
COPY fufulinks_ai ./fufulinks_ai
USER 10002:10002
ENV PATH="/app/.venv/bin:$PATH"
CMD ["python", "-m", "uvicorn", "fufulinks_ai.api:app", "--host", "0.0.0.0", "--port", "8090", "--no-access-log"]
