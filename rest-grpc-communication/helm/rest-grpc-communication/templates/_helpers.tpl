{{/*
Chart name.
*/}}
{{- define "rgc.name" -}}
{{- default .Chart.Name .Values.nameOverride | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/*
Fully qualified app name (release-prefixed unless the release name already contains the chart name).
*/}}
{{- define "rgc.fullname" -}}
{{- if .Values.fullnameOverride }}
{{- .Values.fullnameOverride | trunc 63 | trimSuffix "-" }}
{{- else }}
{{- $name := default .Chart.Name .Values.nameOverride }}
{{- if contains $name .Release.Name }}
{{- .Release.Name | trunc 63 | trimSuffix "-" }}
{{- else }}
{{- printf "%s-%s" .Release.Name $name | trunc 63 | trimSuffix "-" }}
{{- end }}
{{- end }}
{{- end }}

{{- define "rgc.chart" -}}
{{- printf "%s-%s" .Chart.Name .Chart.Version | replace "+" "_" | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/*
Common labels shared by every object.
*/}}
{{- define "rgc.labels" -}}
helm.sh/chart: {{ include "rgc.chart" . }}
app.kubernetes.io/name: {{ include "rgc.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/part-of: {{ include "rgc.name" . }}
{{- end }}

{{/*
Per-component helpers. Call with: (dict "ctx" $ "component" "order-service")
*/}}
{{- define "rgc.componentFullname" -}}
{{- printf "%s-%s" (include "rgc.fullname" .ctx | trunc 40 | trimSuffix "-") .component | trunc 63 | trimSuffix "-" }}
{{- end }}

{{- define "rgc.selectorLabels" -}}
app.kubernetes.io/name: {{ include "rgc.name" .ctx }}
app.kubernetes.io/instance: {{ .ctx.Release.Name }}
app.kubernetes.io/component: {{ .component }}
{{- end }}

{{- define "rgc.componentLabels" -}}
{{ include "rgc.labels" .ctx }}
app.kubernetes.io/component: {{ .component }}
{{- end }}

{{/*
Image reference. Call with: (dict "ctx" $ "image" .Values.orderService.image)
*/}}
{{- define "rgc.image" -}}
{{- $registry := .ctx.Values.global.imageRegistry | default "" -}}
{{- $tag := .image.tag | default .ctx.Chart.AppVersion -}}
{{- if $registry -}}
{{- printf "%s/%s:%s" $registry .image.repository $tag -}}
{{- else -}}
{{- printf "%s:%s" .image.repository $tag -}}
{{- end -}}
{{- end }}

{{/*
Service names, used to build cross-service addresses.
*/}}
{{- define "rgc.frontendUi.fullname" -}}
{{- include "rgc.componentFullname" (dict "ctx" . "component" "frontend-ui") }}
{{- end }}
{{- define "rgc.orderService.fullname" -}}
{{- include "rgc.componentFullname" (dict "ctx" . "component" "order-service") }}
{{- end }}
{{- define "rgc.paymentService.fullname" -}}
{{- include "rgc.componentFullname" (dict "ctx" . "component" "payment-service") }}
{{- end }}
{{- define "rgc.postgresql.fullname" -}}
{{- include "rgc.componentFullname" (dict "ctx" . "component" "postgresql") }}
{{- end }}

{{/*
Database connection settings (bundled PostgreSQL or external database).
*/}}
{{- define "rgc.db.host" -}}
{{- if .Values.postgresql.enabled -}}
{{- include "rgc.postgresql.fullname" . -}}
{{- else -}}
{{- required "externalDatabase.host is required when postgresql.enabled=false" .Values.externalDatabase.host -}}
{{- end -}}
{{- end }}

{{- define "rgc.db.port" -}}
{{- if .Values.postgresql.enabled -}}
{{- .Values.postgresql.service.port -}}
{{- else -}}
{{- .Values.externalDatabase.port -}}
{{- end -}}
{{- end }}

{{- define "rgc.db.jdbcUrl" -}}
{{- printf "jdbc:postgresql://%s:%v/%s" (include "rgc.db.host" .ctx) (include "rgc.db.port" .ctx) .database -}}
{{- end }}

{{/*
True when the chart must render its own DB credentials Secret.
*/}}
{{- define "rgc.db.createSecret" -}}
{{- if or .Values.postgresql.enabled (not .Values.externalDatabase.existingSecret) -}}
true
{{- end -}}
{{- end }}

{{- define "rgc.db.secretName" -}}
{{- if and (not .Values.postgresql.enabled) .Values.externalDatabase.existingSecret -}}
{{- .Values.externalDatabase.existingSecret -}}
{{- else -}}
{{- printf "%s-db" (include "rgc.fullname" .) | trunc 63 | trimSuffix "-" -}}
{{- end -}}
{{- end }}

{{- define "rgc.db.usernameKey" -}}
{{- if and (not .Values.postgresql.enabled) .Values.externalDatabase.existingSecret -}}
{{- .Values.externalDatabase.existingSecretUsernameKey -}}
{{- else -}}
username
{{- end -}}
{{- end }}

{{- define "rgc.db.passwordKey" -}}
{{- if and (not .Values.postgresql.enabled) .Values.externalDatabase.existingSecret -}}
{{- .Values.externalDatabase.existingSecretPasswordKey -}}
{{- else -}}
password
{{- end -}}
{{- end }}

{{/*
Datasource credential env vars (from the DB Secret).
*/}}
{{- define "rgc.db.credentialsEnv" -}}
- name: SPRING_DATASOURCE_USERNAME
  valueFrom:
    secretKeyRef:
      name: {{ include "rgc.db.secretName" . }}
      key: {{ include "rgc.db.usernameKey" . }}
- name: SPRING_DATASOURCE_PASSWORD
  valueFrom:
    secretKeyRef:
      name: {{ include "rgc.db.secretName" . }}
      key: {{ include "rgc.db.passwordKey" . }}
{{- end }}

{{/*
initContainer that blocks until the bundled PostgreSQL accepts TCP connections.
*/}}
{{- define "rgc.waitForDb" -}}
{{- if .Values.postgresql.enabled }}
- name: wait-for-db
  image: {{ .Values.waitForDb.image }}
  imagePullPolicy: {{ .Values.waitForDb.pullPolicy }}
  command:
    - sh
    - -c
    - |
      until nc -z -w 2 {{ include "rgc.db.host" . }} {{ include "rgc.db.port" . }}; do
        echo "waiting for {{ include "rgc.db.host" . }}:{{ include "rgc.db.port" . }}"; sleep 2;
      done
  securityContext:
    runAsNonRoot: true
    runAsUser: 10001
    runAsGroup: 10001
    allowPrivilegeEscalation: false
    readOnlyRootFilesystem: true
    capabilities:
      drop: ["ALL"]
  resources:
    {{- toYaml .Values.waitForDb.resources | nindent 4 }}
{{- end }}
{{- end }}

{{/*
Generic HPA. Call with: (dict "ctx" $ "component" "order-service" "values" .Values.orderService)
*/}}
{{- define "rgc.hpa" -}}
{{- if .values.autoscaling.enabled }}
apiVersion: autoscaling/v2
kind: HorizontalPodAutoscaler
metadata:
  name: {{ include "rgc.componentFullname" . }}
  labels:
    {{- include "rgc.componentLabels" . | nindent 4 }}
spec:
  scaleTargetRef:
    apiVersion: apps/v1
    kind: Deployment
    name: {{ include "rgc.componentFullname" . }}
  minReplicas: {{ .values.autoscaling.minReplicas }}
  maxReplicas: {{ .values.autoscaling.maxReplicas }}
  metrics:
    - type: Resource
      resource:
        name: cpu
        target:
          type: Utilization
          averageUtilization: {{ .values.autoscaling.targetCPUUtilizationPercentage }}
    {{- with .values.autoscaling.targetMemoryUtilizationPercentage }}
    - type: Resource
      resource:
        name: memory
        target:
          type: Utilization
          averageUtilization: {{ . }}
    {{- end }}
{{- end }}
{{- end }}
