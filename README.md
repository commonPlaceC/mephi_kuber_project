# Маршрут запроса

HTTP-сервис для коротких сообщений о доставке. Java 17 и Spring Boot 3.5.12. При запуске приложение читает 36 английских и русских фраз из `application/src/main/resources/examples.tsv`. Примеры поровну распределены по классам positive, negative и neutral.

## От фразы к классу

`CentroidIndex` приводит слова к нижнему регистру и считает для каждого термина вес TF-IDF. Вектор каждого примера нормируется. Для класса модель суммирует такие векторы и нормирует их сумму. При запросе приложение вычисляет косинусное сходство между вектором фразы и тремя направлениями классов. При отсутствии известных слов или равном лучшем результате возвращается neutral. Небольшой учебный корпус позволяет повторить опыт локально. Отрицания и значения слов вне словаря ограничивают точность классификации.

## Сборка

Для команд нужны JDK 17 или 21, Maven 3.9, Docker, Minikube, kubectl, Helm 3, Python 3 и curl. Пример рассчитан на Linux или Linux-ВМ на Mac. В командной оболочке перейдите в каталог «Исходный код».

```sh
mvn -f application/pom.xml clean package
docker build -t dispatch-tone:2 application
docker image inspect dispatch-tone:2 --format '{{.Size}} bytes, {{.Architecture}}'
```

Dockerfile создаёт сокращённый Java runtime с jlink. В финальном слое лежат runtime и JAR приложения. HTTP обслуживает пользователь 12001. Контейнер слушает порт 8080.

## Кластер и рабочая нагрузка

В Linux-ВМ выделите ресурсы для запуска двух узлов Docker. В эксперименте каждому узлу заданы четыре vCPU и 8192 МБ. Для доступа к Ingress на macOS команды ниже можно выполнить из оболочки той же ВМ.

```sh
minikube start -p final-project --driver=docker --nodes=2 --cpus=4 --memory=8192mb
kubectl config use-context final-project
minikube -p final-project addons enable metrics-server
minikube -p final-project addons enable ingress
kubectl wait --for=condition=Ready node --all --timeout=5m
minikube -p final-project image load dispatch-tone:2
kubectl apply -f cluster/01-traces.yaml
```

Для пустого кластера разверните Elasticsearch и Kibana по [инструкции хранилища](cluster/standalone/README.md). До подключения Fluent Bit создайте индекс dispatch-events. В эксперименте сервис хранилища находился по адресу elasticsearch.telemetry:9200. Далее из этого каталога:

```sh
kubectl apply -f cluster/02-events.yaml
kubectl apply -f cluster/03-api.yaml
kubectl apply -f cluster/04-entry.yaml
kubectl apply -f cluster/05-capacity.yaml
kubectl -n dispatch rollout status deployment/tone-api
kubectl -n dispatch get pod,svc,ingress,hpa
curl -i -H 'Host: dispatch.test' "http://$(minikube -p final-project ip)/api/sentiment?text=hello"
```

В ответе ожидается positive. Заголовок X-Replica указывает под, обслуживший запрос. Иной путь через Service типа LoadBalancer открывается при работающем `minikube -p final-project tunnel` в отдельном терминале. Когда в `kubectl -n dispatch get svc tone-api` появится EXTERNAL-IP, отправьте GET на порт 8188 этого адреса.

## Мониторинг

Каталог monitoring — самостоятельный Helm chart. В namespace route-observe он устанавливает Prometheus и Grafana с источниками JVM metrics, Dispatch events и Request spans. Prometheus каждые четыре секунды обращается к /actuator/prometheus у подов tone-api. На чтение списка подов ему выдана роль в namespace dispatch. Настроенный в приложении адрес вывода OTLP указывает на HTTP-приёмник Jaeger.

```sh
helm lint monitoring
helm upgrade --install route ./monitoring -n route-observe --create-namespace --wait
helm status route -n route-observe
kubectl -n route-observe get deploy,pod,svc
kubectl -n route-observe port-forward svc/board 3300:3000
```

Дашборд импортируется из route.json автоматически при запуске Grafana. Интерфейс доступен по адресу http://127.0.0.1:3300/d/dispatch-route-overview . При первом запуске Helm создаёт пароль в Secret board-login и сохраняет его при обновлении релиза. Если на учебном стенде образы предварительно загружены на один узел, передайте Helm параметр `--set preferredNode=имя-узла`. В этом опыте использовался узел final-project.

На дашборде «Маршрут запроса» представлены частота запросов, загрузка CPU, занятая память heap, журнал классификации и трассы HTTP. Данные от новых запросов появятся после интервала сбора. При локальном доступе учётная запись Grafana — admin, пароль хранится в ключе password объекта board-login.

## Балансировка, автомасштабирование и трассировки

```sh
python3 cluster/traffic.py "$(minikube -p final-project ip)" --rps 50 --seconds 110
python3 cluster/verify_event.py
```

Во время нагрузки наблюдайте в отдельном терминале `kubectl -n dispatch get hpa,pods -w`. HPA управляет 3–5 репликами, целевое среднее использование CPU равно 65% от запроса 60m. Для уменьшения числа реплик установлено 45-секундное окно стабилизации. Итог зависит от скорости узлов и доступности метрик.

Проверка verify_event.py запускается в Linux-ВМ с Docker-драйвером и активным контекстом final-project. Скрипт передаёт W3C traceparent через Ingress, сопоставляет HTTP-ответ с записью Elasticsearch и проверяет идентификатор серверного спана в Jaeger. Классифицированный текст в журнал не записывается.
