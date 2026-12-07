# Сервис dispatch-tone

Классификатор по центроидам TF-IDF читает examples.tsv из JAR и обрабатывает запросы через GET /api/sentiment?text=hello. При успешной классификации ответ содержит поле sentiment и заголовок X-Replica. Допустимая длина сообщения составляет 1–4096 символов. Пустая строка и превышение лимита возвращают HTTP 400.

Сборка из этого каталога:

```sh
mvn clean package
docker build -t dispatch-tone:2 .
docker run --rm -p 127.0.0.1:8080:8080 --memory=256m dispatch-tone:2
```

В отдельном терминале:

```sh
curl -i 'http://127.0.0.1:8080/api/sentiment?text=hello'
curl -sS 'http://127.0.0.1:8080/actuator/health'
curl -sS 'http://127.0.0.1:8080/actuator/prometheus' | head
```

Для отправки спанов передайте MANAGEMENT_OTLP_TRACING_ENDPOINT, например http://jaeger.dispatch:4318/v1/traces. В рабочем Deployment установлен этот адрес. Трассы и журнал JSON связаны через поля traceId и spanId.
