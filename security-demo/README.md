# security-demo: intentionally insecure samples for the STO demo

Nothing in this folder is built, packaged or deployed. The product-catalog app in `app/` does not use it.
It exists so that the scanners in `harness/pipeline-5-sto-security.yaml` have real findings to show:

| Folder | Scanner that should flag it | What is wrong on purpose |
| --- | --- | --- |
| `legacy-service/pom.xml` | OSV Scanner, OWASP Dependency-Check | Old log4j-core (Log4Shell), jackson-databind, commons-collections, commons-text |
| `legacy-service/src/...` | Semgrep (SAST) | SQL built by string concatenation, MD5 hashing, weak random, command injection |
| `terraform/` | Checkov (IaC) | Public S3 bucket, no encryption, SSH open to 0.0.0.0/0 |
| `k8s/` | Checkov (IaC) | Privileged container, runs as root, no limits, `latest` tag |
| `Dockerfile.legacy` | Checkov (IaC) | Root user, `latest` base image, no HEALTHCHECK |

No real or fake credentials are committed here. Gitleaks scans the whole repository and should report it clean.
Delete this folder (or exclude it in the scan steps) when you want a clean run.
