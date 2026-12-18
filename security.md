# Security

Security rules for this repository. Marked blocks are maintained by Harness remediation. Text outside those blocks is left as written.


<!-- harness-remediation:sec-k8s-container-limits -->
### sec-k8s-container-limits — Set resource limits on every container

Every container in raw manifests and in the Helm chart declares memory and ephemeral-storage limits (chart defaults live in values.yaml and render via toYaml .Values.resources). Add both when introducing a container.
<!-- /harness-remediation -->

<!-- harness-remediation:sec-k8s-sa-automount -->
### sec-k8s-sa-automount — Disable service account token automount by default

Neither the app nor postgres calls the Kubernetes API, so pods set automountServiceAccountToken: false (chart value serviceAccount.automount, default false). Enable it only for a workload that needs the API, and bind it to RBAC then.
<!-- /harness-remediation -->
