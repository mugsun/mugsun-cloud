{{- define "mugsun.fullname" -}}
{{- printf "%s-%s" .Release.Name .serviceName | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "mugsun.labels" -}}
app.kubernetes.io/part-of: mugsun-cloud
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/component: {{ .serviceName }}
{{- end -}}
