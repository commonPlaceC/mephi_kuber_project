# Журналы на новом кластере

Этот вариант предназначен для чистого учебного Minikube. Нужен стандартный StorageClass для тома на 2 ГиБ. В развёрнутом для отчёта стенде Elasticsearch и Kibana 8.17.3 уже работали в namespace telemetry. Манифест ниже используют при самостоятельном повторении в новом кластере. Сервисы доступны внутри кластера, доступ с хоста открывается через port-forward.

Из этого каталога запустите в выбранном контексте Kubernetes:

```sh
kubectl apply -f storage.yaml
kubectl -n telemetry rollout status deployment/event-search --timeout=6m
kubectl -n telemetry rollout status deployment/event-browser --timeout=6m
kubectl -n telemetry port-forward service/elasticsearch 19200:9200
```

В другом терминале создайте индекс **до первого запуска Fluent Bit** из `../02-events.yaml`. Так Elasticsearch запишет идентификаторы трассировок как ключевые слова и сохранит время события в поле даты.

```sh
curl -fsS -X PUT http://127.0.0.1:19200/dispatch-events \
  -H 'Content-Type: application/json' --data-binary @event-schema.json
curl -fsS http://127.0.0.1:19200/dispatch-events/_mapping
```

Если индекс уже существует, выполните только второй запрос. Для существующего индекса проверьте типы полей по `event-schema.json`. У Elasticsearch тип сохранённого поля изменить на месте нельзя. До переноса документов не удаляйте существующий индекс.

Для просмотра Kibana откройте `kubectl -n telemetry port-forward service/kibana 15601:5601`, затем перейдите на http://127.0.0.1:15601. В Discover создайте представление данных с шаблоном `dispatch-events` и полем времени `@timestamp`.
