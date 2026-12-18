<h1 align="center">Harness Security Testing Orchestration</h1>

<p align="center">
  <b>Every scanner. One pipeline. One list of what to fix.</b>
</p>

<p align="center">
  <img alt="Harness STO" src="https://img.shields.io/badge/Harness-STO-0278D5?style=for-the-badge">
  <img alt="8 scanners" src="https://img.shields.io/badge/scanners-8-6F42C1?style=for-the-badge">
  <img alt="3 stages" src="https://img.shields.io/badge/stages-3-2EA043?style=for-the-badge">
  <img alt="About 5 minutes" src="https://img.shields.io/badge/run%20time-~5%20min-F0883E?style=for-the-badge">
  <img alt="AI fix PRs" src="https://img.shields.io/badge/AI-fix%20PRs-DB61A2?style=for-the-badge">
</p>

This guide walks through Harness STO from a code push to a merged fix, using one working pipeline as the
example. Use it to follow along during a demo, share it afterwards, or as a checklist when you add STO to
your own pipelines.

| | |
| --- | --- |
| Reference pipeline | [STO Security Demo in Pipeline Studio](https://app.harness.io/ng/account/jDOmhrFmSOGZJ1C91UC_hg/all/orgs/testprameet/projects/testproj/pipelines/sto_security_demo/pipeline-studio) (needs access to the demo account) |
| Pipeline YAML | [`harness/pipeline-5-sto-security.yaml`](../harness/pipeline-5-sto-security.yaml), free to copy |
| Demo source | [prameetu20codes/harness-release-demo](https://github.com/prameetu20codes/harness-release-demo/tree/sto-demo), branch `sto-demo` |
| Harness docs | [Scan code end to end with STO](https://developer.harness.io/security-testing-orchestration/use-sto/scan-code-end-to-end-with-sto) |

## Contents

1. [The problem STO solves](#the-problem-sto-solves)
2. [At a glance](#at-a-glance)
3. [Architecture](#architecture)
4. [The demo in five acts](#the-demo-in-five-acts)
5. [Scanner line-up](#scanner-line-up)
6. [The reference pipeline, stage by stage](#the-reference-pipeline-stage-by-stage)
7. [Working with results](#working-with-results)
8. [Governance: gates, policies and exemptions](#governance-gates-policies-and-exemptions)
9. [AI remediation and triage](#ai-remediation-and-triage)
10. [Integrations, access control and infrastructure](#integrations-access-control-and-infrastructure)
11. [Terminology](#terminology)
12. [Adding STO to your own pipeline](#adding-sto-to-your-own-pipeline)
13. [FAQ](#faq)

## The problem STO solves

A typical team runs four or five security tools. One reads source code, one checks libraries, one checks
images, one checks Terraform. Each writes its own report, uses its own idea of "high", and repeats the same
CVE that another tool already found. Developers get a pile of PDFs and a failed build with no context, and
the security team can't say which application is getting better or worse.

STO puts those tools inside the Harness pipeline and turns their output into one deduplicated list of issues
per application, with one severity scale. Then it lets you act on that list in the same place:

- fail or pause the pipeline on rules you choose
- enforce the same rules on every pipeline with OPA policies
- accept a known risk through an approved, time-limited exemption
- open a Jira ticket
- let Harness AI explain the issue and raise a pull request with the fix

STO has no scanning engine of its own. It runs dozens of open source and commercial scanners (Semgrep,
Trivy, Snyk, SonarQube, Checkmarx, Veracode, Wiz, Prisma Cloud and more) and reads SARIF or STO JSON from
anything else. You keep the tools and licences you already have.

## At a glance

What one run of the reference pipeline did on the `sto-demo` branch (December 2026):

<table>
  <tr>
    <td align="center"><h2>8</h2>scanners<br>in parallel</td>
    <td align="center"><h2>~4.5 min</h2>push to<br>security gate</td>
    <td align="center"><h2>227</h2>critical, high and<br>medium findings</td>
    <td align="center"><h2>31</h2>criticals that<br>stopped the release</td>
    <td align="center"><h2>1 click</h2>from finding<br>to fix PR</td>
  </tr>
</table>

Where those findings came from:

```mermaid
pie showData
    title Critical, high and medium findings by scanner
    "OSV Scanner (SCA)" : 77
    "Checkov (IaC)" : 56
    "Grype (container)" : 32
    "Aqua Trivy (container)" : 31
    "Semgrep (SAST)" : 16
    "SonarQube (SAST)" : 15
```

> [!NOTE]
> Gitleaks reported zero on purpose: no credentials are committed to the demo repo. Counts move as the
> vulnerability databases are updated, so expect slightly different numbers on each run.

## Architecture

```mermaid
flowchart LR
    dev(["Developer push<br/>or pull request"]) --> git[("Git repository<br/>GitHub, GitLab, Bitbucket,<br/>Harness Code")]
    git --> trigger["Pipeline trigger"]

    subgraph pipeline["Harness pipeline"]
        direction TB
        s1["Stage 1 · Code security<br/>secrets, SAST, SCA, IaC<br/>in parallel"]
        s2["Stage 2 · Build and scan<br/>tests, SonarQube, image,<br/>container scans, SBOM"]
        s3{"Stage 3 · Security gate<br/>criticals found?"}
        s1 --> s2 --> s3
    end

    trigger --> s1

    subgraph scanners["Scanners as STO steps"]
        direction TB
        oss["Open source<br/>Gitleaks · Semgrep · OSV<br/>OWASP DC · Checkov<br/>Trivy · Grype"]
        ext["External services<br/>SonarQube · Snyk · Wiz ..."]
    end

    s1 -.-> oss
    s2 -.-> oss
    s2 -.-> ext
    s2 --> registry[("Container<br/>registry")]

    subgraph sto["STO back end"]
        direction TB
        norm["Normalize severity<br/>and deduplicate"]
        base["Compare with baseline<br/>new vs existing"]
        store[("Issues per<br/>target and variant")]
        norm --> base --> store
    end

    oss --> norm
    ext --> norm

    store --> ui["Vulnerabilities tab<br/>and dashboards"]
    store --> gov["Governance<br/>fail_on_severity · OPA<br/>exemptions · approvals"]
    store --> ai["Harness AI<br/>remediation and triage"]
    store --> jira["Jira tickets"]
    ai --> pr(["Fix pull request"])
    pr --> git
    gov --> s3

    classDef harness fill:#0278D5,stroke:#01579B,color:#fff
    classDef scan fill:#6F42C1,stroke:#4B2A8A,color:#fff
    classDef stoc fill:#2EA043,stroke:#1A7F37,color:#fff
    classDef out fill:#F0883E,stroke:#BC4C00,color:#fff
    classDef aic fill:#DB61A2,stroke:#9E3670,color:#fff
    class s1,s2,s3,trigger harness
    class oss,ext scan
    class norm,base,store stoc
    class ui,gov,jira out
    class ai,pr aic
```

How to read it:

1. A code change triggers the pipeline.
2. Each scanner runs as its own step, in a container on Harness Cloud or on your own build infrastructure.
3. Every step sends its results to the STO back end. STO maps each tool's severity onto one scale, merges
   duplicates across tools, and marks each issue as new or existing against the baseline.
4. That issue list feeds the UI, the gates and policies, Jira and the AI agents. The agents send fixes back
   to Git as pull requests, and the loop starts again.

## The demo in five acts

| Act | What you see | Where to click |
| --- | --- | --- |
| 1. Push | A commit on `sto-demo` starts the pipeline. Five code scans start at the same time. | Pipeline execution graph |
| 2. Build and scan | Tests pass, SonarQube runs, the image is built and pushed, Trivy and Grype scan it while Syft writes the SBOM. | Stage 2, then the step logs |
| 3. One list | 200+ findings from eight tools appear in one view with one severity scale. Duplicates are merged. | Vulnerabilities tab |
| 4. The gate | 31 criticals, so the pipeline pauses for security sign-off. With zero criticals it would carry on alone. | Security gate stage |
| 5. The fix | Harness AI explains an issue and raises a pull request that bumps the vulnerable library. | Issue details, then GitHub |

## Scanner line-up

| | Category | Scanner | Planted in `security-demo/` to trigger it |
| --- | --- | --- | --- |
| 🔑 | Secrets | Gitleaks | Nothing. The repo is clean on purpose. |
| 🧩 | SAST | Semgrep | SQL built by string concatenation, MD5, weak random, command injection |
| 🧩 | SAST | SonarQube (SonarQube Cloud) | Bugs, code smells and security hotspots in the Java app |
| 📦 | SCA | OSV Scanner | Old log4j-core (Log4Shell), jackson-databind, commons-collections |
| 📦 | SCA | OWASP Dependency-Check | The same libraries, checked against the NVD |
| 🏗️ | IaC | Checkov | Public S3 bucket, SSH open to the world, privileged pod, root Dockerfile |
| 🐳 | Container | Aqua Trivy | OS and library CVEs in the built image |
| 🐳 | Container | Grype | The same image, as a second opinion |
| 🧾 | Supply chain | Syft (SBOM step) | Lists every component in the image. Not a scanner, so no findings. |

Two scanners per category is deliberate. Trivy and Grype often report the same CVE, and STO shows it once
with both tools listed. That is deduplication, live.

The planted files are described in [`security-demo/README.md`](../security-demo/README.md). The real
application in `app/` does not use them.

## The reference pipeline, stage by stage

```mermaid
flowchart LR
    subgraph A["1 · Code security"]
        direction TB
        a1["Gitleaks"]
        a2["Semgrep"]
        a3["OSV Scanner"]
        a4["OWASP DC"]
        a5["Checkov"]
    end
    subgraph B["2 · Build and scan image"]
        direction TB
        b1["Unit tests"] --> b2["SonarQube"] --> b3["Build and push"]
        b3 --> b4["Trivy"]
        b3 --> b5["Grype"]
        b3 --> b6["SBOM"]
        b4 --> b7["Security summary"]
        b5 --> b7
        b6 --> b7
    end
    subgraph C["3 · Security gate"]
        c1["Approval<br/>if criticals > 0"]
    end
    A --> B --> C
```

### Run-time inputs and variables

| Variable | Purpose |
| --- | --- |
| `fail_on_severity` | Run-time input: `none`, `critical`, `high`, `medium` or `low`, applied to every scan step. Use `none` to see every result, or `critical` to show a build failing on the spot. |
| `image_repo` | Docker Hub repository for the built image. |
| `sonar_host` | SonarQube server URL: `https://sonarqube.us` for SonarQube Cloud US, `https://sonarcloud.io` for EU. |
| `sonar_org`, `sonar_project_key` | SonarQube Cloud organization and project. |

### Stage 1: Code security

A Security Tests stage. Five scans run in parallel against the repository, so the stage takes about as long
as the slowest scanner. The stage retries once on infrastructure errors.

### Stage 2: Build and scan image

A CI stage:

1. Unit tests with Maven. JUnit reports appear in the Tests tab.
2. SonarQube scan. It reuses the compiled classes from the test step and passes the pipeline's branch, so
   results land under the right branch in SonarQube and in STO.
3. Build the Docker image and push it with tag `sto-<sequenceId>`.
4. Trivy and Grype scan the pushed image while Syft generates the SBOM.
5. Security summary. A short script reads every scanner's output variables, prints one table, and exports
   `TOTAL_CRITICAL`. It runs even when an earlier step failed.

### Stage 3: Security gate

```mermaid
flowchart LR
    sum["Security summary<br/>TOTAL_CRITICAL"] --> q{"Any criticals?"}
    q -- "No" --> done(["Pipeline completes,<br/>nobody waits"])
    q -- "Yes" --> ask["Approval request<br/>to security team"]
    ask -- "Approve" --> ok(["Release continues"])
    ask -- "Reject" --> stop(["Pipeline stops"])
```

An Approval stage that runs only when `TOTAL_CRITICAL` is above zero. The approval message shows the
critical count and the image tag, so the approver knows what they are signing off.

> [!TIP]
> This is one style of gate. For a stricter one, use `NEW_CRITICAL` so a change is blocked only for issues
> it introduced, or move the rule into an OPA policy so every pipeline in the org follows it.

### Results from the example run

| Scanner | Critical | High | Medium |
| --- | ---: | ---: | ---: |
| Gitleaks | 0 | 0 | 0 |
| Semgrep | 0 | 3 | 13 |
| OSV Scanner | **16** | 44 | 17 |
| Checkov | 0 | 56 | 0 |
| Aqua Trivy | **7** | 13 | 11 |
| Grype | **7** | 20 | 5 |
| SonarQube | **1** | 3 | 11 |
| **Total** | **31** | **139** | **57** |

## Working with results

Every execution has a Vulnerabilities tab: all issues from all scanners in that run, in one view.

- Filter by severity, scanner, target, scan type, and new versus existing.
- Open an issue to see the description, CVE or rule ID, every occurrence (file and line, or package path),
  reference links, and which scanners reported it.
- From an issue, request an exemption, create a Jira ticket, ask Harness AI for a fix, or open a pull
  request for repository findings.

Across runs:

- Test Targets lists every target and its variants. This is where you set each target's baseline.
- Exemptions shows pending, approved, rejected and expired exemptions for the project.
- Security Testing dashboards show issue trends by severity, scanner, target and pipeline. You can build
  custom dashboards on the same data.

## Governance: gates, policies and exemptions

Pick the lightest control that does the job:

| Control | Lives in | Use it for |
| --- | --- | --- |
| `fail_on_severity` | Each scan step | A blunt rule, such as "fail on any critical". |
| Conditions on output variables | Stage or step `when` | Custom logic, like this pipeline's gate, or `NEW_CRITICAL > 0` to block only new issues. |
| Approval stage or step | Pipeline | Human sign-off through Harness, Jira or ServiceNow approvals. |
| OPA policies on security tests | Account, org or project policy sets | Central rules for every pipeline: "no critical CVE with a known fix", "block these CVE IDs", "block issues older than N days". A policy can warn or block. |
| Exemptions | Vulnerabilities tab | Accepting one specific risk without loosening the rule for everybody. |

The exemption flow:

```mermaid
sequenceDiagram
    autonumber
    actor Dev as Developer
    participant STO as Harness STO
    actor Sec as Security team
    Dev->>STO: Request exemption with reason, note and duration
    STO->>Sec: Exemption waiting for review
    Sec->>STO: Approve or reject
    STO-->>Dev: Issue marked exempted, with audit trail
    Note over STO: Exempted issues stop counting towards<br/>fail_on_severity and OPA checks
    Note over STO: When the duration ends, the issue counts again
```

## AI remediation and triage

Harness AI works on STO issues in three ways:

| | What it does | What you see |
| --- | --- | --- |
| Remediation guidance | Explains an issue and suggests a code change or version upgrade. You can edit the suggestion. | AI remediation panel on the issue, then a PR from the UI |
| Remediation agents | Run after a scan on the baseline branch and open fix PRs on their own. One handles code findings (SAST, secrets), another handles dependency upgrades (SCA, container libraries). | PRs in your Git provider, and agent activity on each issue |
| Triage agent | Reviews findings and flags likely false positives, with its reasoning. | Triage notes on the issue, ready for an exemption |

The remediation loop:

```mermaid
sequenceDiagram
    autonumber
    participant Git
    participant Pipe as Harness pipeline
    participant STO as STO
    participant AI as Remediation agent
    Git->>Pipe: Push to main
    Pipe->>STO: Scan results
    STO->>AI: Fixable issues on the baseline
    AI->>Git: Pull request, e.g. bump postgresql in pom.xml
    Git->>Pipe: PR build re-runs the scans
    Pipe->>STO: Issue no longer found, marked fixed
```

You control how far an upgrade may go (patch, minor or major), whether unreachable code is skipped, and
whether a validation pipeline must pass before the PR opens.

> [!NOTE]
> Agents act on the baseline branch only. They make a few focused PRs per run, often one per library, and
> leave findings with no published fix or a breaking upgrade for manual review, with a reason.

## Integrations, access control and infrastructure

| Area | What is supported |
| --- | --- |
| Git providers | GitHub, GitLab, Bitbucket, Azure Repos and Harness Code |
| Ticketing | Jira tickets created from issues, linked back to Harness |
| Notifications | Pipeline notifications by email, Slack, Microsoft Teams or webhook |
| Any other scanner | SARIF or STO JSON through the Custom Ingest step |
| Supply chain | SBOM, SLSA provenance and policy checks with Harness Supply Chain Security |
| Access control | Built-in roles: Security Testing Developer (run scans, view issues, request exemptions) and Security Testing SecOps (also approve exemptions, manage settings). Standard Harness RBAC, resource groups and audit trail. |
| Build infrastructure | Harness Cloud, Kubernetes, VMs on AWS, Azure or GCP, and local Docker runners. Scanner images can come from your private registry. |
| Deployment | Harness SaaS and Self-Managed Enterprise Edition, including offline installs. Harness AI features need SaaS, and SaaS-based scanners need network access to their service. |

## Terminology

<details open>
<summary><b>Scan types</b></summary>

| Term | Meaning |
| --- | --- |
| SAST | Static application security testing. Reads source code for insecure patterns such as SQL injection. Semgrep, SonarQube. |
| SCA | Software composition analysis. Checks open source dependencies for known CVEs and licence issues. OSV Scanner, OWASP Dependency-Check, Snyk. |
| Secrets detection | Finds passwords, keys and tokens committed to Git. Gitleaks. |
| IaC scanning | Checks Terraform, Kubernetes, Helm and Dockerfiles for misconfiguration. Checkov. |
| Container scanning | Checks OS packages and libraries inside a built image. Trivy, Grype. |
| DAST | Dynamic testing. Attacks a running app over HTTP. OWASP ZAP. Not used in this pipeline. |
| SBOM | Software bill of materials: every component in an image. Syft. |

</details>

<details open>
<summary><b>STO concepts</b></summary>

| Term | Meaning |
| --- | --- |
| Target | What is scanned. Three types: `repository` (code), `container` (an image), `instance` (a running app). |
| Variant | A version of a target: a branch for code, a tag for images. `main` and `sto-demo` are variants of one target. |
| Baseline | The variant you compare against, usually `main` or the release tag. |
| New vs existing | New means found in this scan but not in the baseline. Lets you block what a change introduced, not the backlog. |
| Scan mode | Orchestration: STO runs the scanner. Extraction: STO pulls results the tool already holds, for example from a SonarQube server. Ingestion: you run the tool and STO reads its output file. |
| Normalization | Mapping every tool's severity onto one scale: Critical, High, Medium, Low, Info. |
| Deduplication | Merging the same issue from several scanners, or several places, into one issue. |
| Occurrence | One location of an issue: a file and line, or a package path. |
| `fail_on_severity` | Step setting. Fails the step if an issue at or above that severity is found. |
| Exemption | An approved, time-limited decision to ignore an issue, with a reason and an audit record. |
| OPA policy | A Rego rule that Harness checks against scan results. |
| Output variables | Counts every STO step exports, such as `CRITICAL`, `HIGH`, `NEW_CRITICAL`, for later steps and conditions. |

</details>

## Adding STO to your own pipeline

```mermaid
flowchart LR
    p1["1 · Start small<br/>Gitleaks, Semgrep,<br/>OSV, Trivy"] --> p2["2 · Observe<br/>fail_on_severity: none"]
    p2 --> p3["3 · Set baselines<br/>usually main"]
    p3 --> p4["4 · Gate new issues<br/>NEW_CRITICAL"]
    p4 --> p5["5 · Scale with OPA<br/>org-wide policy"]
    p5 --> p6["6 · Turn on AI fixes"]
    p6 --> p7["7 · Add the tools<br/>you already own"]
```

1. Start with one repository and free scanners that need no server: Gitleaks, Semgrep, OSV Scanner, Trivy.
2. Add a Security Tests stage, or STO steps in your CI stage, with `target.detection: auto` so STO names the
   target from the repo and the variant from the branch. Keep `fail_on_severity: none` for the first runs
   and agree with the security team what should block a release.
3. Set each target's baseline on the Test Targets page.
4. Gate on `NEW_CRITICAL` first so nobody is blocked by old issues, then tighten.
5. Move the rule into an OPA policy set at org or account level to cover every pipeline.
6. Turn on AI remediation where teams are ready to review bot PRs.
7. Add commercial scanners you already pay for (SonarQube, Snyk, Checkmarx, Wiz and others) so their
   results join the same list.

Copying the reference YAML and changing the connectors, `image_repo` and SonarQube variables is the
fastest start.

## FAQ

<details>
<summary><b>Do we have to replace our current scanners?</b></summary>

No. STO runs or reads the tools you already use. Keep the licences and see their results in the same view.
</details>

<details>
<summary><b>How is this different from running a scanner in a Run step?</b></summary>

A Run step gives you a log and an exit code. An STO step sends results to Harness, where they are
normalized, deduplicated, compared with a baseline, and available to gates, policies, exemptions, Jira and AI.
</details>

<details>
<summary><b>Why is an issue I just introduced shown as existing?</b></summary>

New versus existing is relative to the baseline. If no baseline is set, or the baseline already has the
issue, it is not new.
</details>

<details>
<summary><b>Two scanners report the same CVE. Does it count twice?</b></summary>

No. STO merges them into one issue and lists both scanners and every occurrence.
</details>

<details>
<summary><b>Can developers silence findings themselves?</b></summary>

They can request an exemption. Only users with approval rights can approve it, and each exemption has a
reason, a scope, an expiry and an audit record.
</details>

<details>
<summary><b>Where does our code go on Harness Cloud?</b></summary>

Each run uses a short-lived, isolated VM that clones the repo, scans it and is destroyed. If code must stay
in your network, run the same pipeline on your own Kubernetes or VM infrastructure.
</details>

<details>
<summary><b>Can STO scan a running application?</b></summary>

Yes, with DAST scanners such as OWASP ZAP, Burp or Nikto against an `instance` target. This pipeline leaves
DAST out to keep the run under five minutes.
</details>

<details>
<summary><b>Why did the AI open fewer PRs than there are findings?</b></summary>

Agents work on the baseline branch, group fixes per library, stay within the allowed upgrade level, and skip
findings with no published fix. The rest are listed for manual review.
</details>

<details>
<summary><b>Does it work with SonarQube Cloud in any region?</b></summary>

Yes. Use `https://sonarcloud.io` (EU) or `https://sonarqube.us` (US) as the server URL, and turn off
Automatic Analysis in SonarQube for projects scanned from the pipeline.
</details>
