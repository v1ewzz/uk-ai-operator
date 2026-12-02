"""Конфигурация из переменных окружения. Секреты в коде не хранятся."""
import os
from dataclasses import dataclass


@dataclass
class Config:
    max_token: str
    max_base: str
    llm_providers: list
    gigachat_credentials: str
    gigachat_scope: str
    gigachat_model: str
    gigachat_ca_bundle: str
    yandex_api_key: str
    yandex_folder_id: str
    yandex_model: str
    integration_url: str
    integration_token: str
    webhook_host: str
    webhook_port: int
    webhook_secret: str
    db_path: str
    log_level: str


def load_config() -> Config:
    e = os.environ.get
    return Config(
        max_token=e("MAX_BOT_TOKEN", ""),
        max_base=e("MAX_API_BASE", "https://platform-api.max.ru"),
        llm_providers=[p.strip() for p in e("LLM_PROVIDERS", "gigachat,yandex").split(",") if p.strip()],
        gigachat_credentials=e("GIGACHAT_CREDENTIALS", ""),
        gigachat_scope=e("GIGACHAT_SCOPE", "GIGACHAT_API_PERS"),
        gigachat_model=e("GIGACHAT_MODEL", "GigaChat-2"),
        gigachat_ca_bundle=e("GIGACHAT_CA_BUNDLE", ""),
        yandex_api_key=e("YANDEX_API_KEY", ""),
        yandex_folder_id=e("YANDEX_FOLDER_ID", ""),
        yandex_model=e("YANDEX_MODEL", "yandexgpt-lite"),
        integration_url=e("INTEGRATION_URL", "http://localhost:8081"),
        integration_token=e("INTEGRATION_TOKEN", ""),
        webhook_host=e("WEBHOOK_HOST", "0.0.0.0"),
        webhook_port=int(e("WEBHOOK_PORT", "8082")),
        webhook_secret=e("WEBHOOK_SECRET", ""),
        db_path=e("DB_PATH", "bot.sqlite3"),
        log_level=e("LOG_LEVEL", "INFO"),
    )
