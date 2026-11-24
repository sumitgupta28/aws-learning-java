{{- define "outbox-cdc.labels" -}}
app.kubernetes.io/part-of: {{ .Chart.Name }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/instance: {{ .Release.Name }}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version }}
{{- end }}

{{- define "outbox-cdc.backend.selector" -}}
app.kubernetes.io/name: {{ .Values.backend.name }}
app.kubernetes.io/instance: {{ .Release.Name }}
{{- end }}

{{- define "outbox-cdc.frontend.selector" -}}
app.kubernetes.io/name: {{ .Values.frontend.name }}
app.kubernetes.io/instance: {{ .Release.Name }}
{{- end }}

{{- define "outbox-cdc.image" -}}
{{- $repo := required (printf "%s.image.repository is required" .name) .image.repository -}}
{{- $tag := required (printf "%s.image.tag is required" .name) .image.tag -}}
{{ printf "%s:%s" $repo $tag }}
{{- end }}
