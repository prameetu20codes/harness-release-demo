<h1 align="center">Harness Security Testing Orchestration</h1>

<p align="center">
  <b>Every scanner. One pipeline. One list of what to fix.</b>
</p>

<p align="center">
  <img alt="Harness STO" src="https://img.shields.io/badge/Harness-STO-0278D5?style=for-the-badge">
  <img alt="SAST SCA IaC Container DAST" src="https://img.shields.io/badge/SAST%20·%20SCA%20·%20IaC%20·%20Container%20·%20DAST-6F42C1?style=for-the-badge">
  <img alt="Policy as code" src="https://img.shields.io/badge/policy-as%20code-2EA043?style=for-the-badge">
  <img alt="AI fix PRs" src="https://img.shields.io/badge/AI-fix%20PRs-DB61A2?style=for-the-badge">
</p>

This guide explains what Harness Security Testing Orchestration (STO) is, how it works, and what you can do
with it: scanning, results, baselines, gates, policies, exemptions and AI remediation. It is product-level,
so it applies to any pipeline. A link to a live example is at the end.

## Contents

1. [Why STO](#why-sto)
2. [How STO works](#how-sto-works)
3. [Terminology](#terminology)
4. [Capabilities at a glance](#capabilities-at-a-glance)
5. [Scanning](#scanning)
6. [Targets, variants and baselines](#targets-variants-and-baselines)
7. [From raw output to one list of issues](#from-raw-output-to-one-list-of-issues)
8. [Governance: gates and policies](#governance-gates-and-policies)
9. [Exemptions](#exemptions)
10. [AI remediation and triage](#ai-remediation-and-triage)
11. [Integrations, access control and infrastructure](#integrations-access-control-and-infrastructure)
12. [Getting started](#getting-started)
13. [See it live](#see-it-live)
14. [FAQ](#faq)

## Why STO

A typical engineering org runs four or five security tools: one for source code, one for open source
libraries, one for container images, one for Terraform and Kubernetes. Each writes its own report, has its
own idea of "high", and repeats CVEs another tool already found. Developers get a failed build and a long
PDF. The security team can't say which applications are getting better or worse.

STO runs those tools as steps in the Harness pipeline and turns everything they find into one deduplicated
list of issues per application, on one severity scale. Then you act on that list in the same place:

- fail or pause a pipeline on rules you choose
- apply the same rules to every pipeline with OPA policies
- accept a known risk through an approved, time-limited exemption
- open a Jira ticket
- let Harness AI explain the issue and raise a pull request with the fix

STO has no scanning engine of its own. It runs dozens of open source and commercial scanners and reads
SARIF or STO JSON from anything else, so you keep the tools and licences you already have.

## How STO works

```mermaid
flowchart LR
    dev(["Developer push<br/>or pull request"]) --> git[("Git repository")]
    git --> pipe["Harness pipeline"]

    subgraph steps["STO scan steps"]
        direction TB
        code["Code<br/>secrets · SAST · SCA · IaC"]
        img["Image<br/>container scanning"]
        app["Running app<br/>DAST"]
    end

    pipe --> code
    pipe --> img
    pipe --> app

    subgraph sto["STO back end"]
        direction TB
        norm["Normalize severity"]
        dedup["Deduplicate"]
        base["Compare with baseline<br/>new vs existing"]
        store[("Issues per<br/>target and variant")]
        norm --> dedup --> base --> store
    end

    code --> norm
    img --> norm
    app --> norm
    ext["Results from external tools<br/>extraction or ingestion"] --> norm

    store --> view["Vulnerabilities tab<br/>and dashboards"]
    store --> gov["Gates and<br/>OPA policies"]
    store --> exm["Exemptions"]
    store --> ai["Harness AI<br/>remediation and triage"]
    store --> jira["Jira"]
    gov --> pipe
    exm --> gov
    ai --> pr(["Fix pull request"])
    pr --> git

    classDef harness fill:#0278D5,stroke:#01579B,color:#fff
    classDef scan fill:#6F42C1,stroke:#4B2A8A,color:#fff
    classDef stoc fill:#2EA043,stroke:#1A7F37,color:#fff
    classDef out fill:#F0883E,stroke:#BC4C00,color:#fff
    classDef aic fill:#DB61A2,stroke:#9E3670,color:#fff
    class pipe harness
    class code,img,app,ext scan
    class norm,dedup,base,store stoc
    class view,gov,exm,jira out
    class ai,pr aic
```

1. A code change triggers a Harness pipeline.
2. Scan steps run the scanners in containers, on Harness Cloud or your own infrastructure. Results from
   tools that run elsewhere can be pulled in too.
3. STO maps every tool's severity onto one scale, merges duplicates, and marks each issue as new or
   existing by comparing with the baseline.
4. The issue list drives everything else: the UI, gates and policies, exemptions, Jira and AI. AI fixes go
   back to Git as pull requests and the loop starts again.

## Terminology

<details open>
<summary><b>Scan types</b></summary>

| Term | Meaning | Example tools |
| --- | --- | --- |
| SAST | Static application security testing. Reads source code for insecure patterns such as SQL injection or weak crypto. | Semgrep, SonarQube, Checkmarx, Veracode |
| SCA | Software composition analysis. Checks open source dependencies for known CVEs and licence problems. | OSV Scanner, OWASP Dependency-Check, Snyk, Black Duck |
| Secrets detection | Finds passwords, keys and tokens committed to Git. | Gitleaks |
| IaC scanning | Checks Terraform, Kubernetes, Helm and Dockerfiles for misconfiguration. | Checkov, Wiz, Prisma Cloud |
| Container scanning | Checks OS packages and libraries inside a built image. | Aqua Trivy, Grype, Snyk Container, Prisma Cloud |
| DAST | Dynamic application security testing. Attacks a running app over HTTP. | OWASP ZAP, Burp, Nikto |
| SBOM | Software bill of materials: every component in an artifact. Produced by Harness Supply Chain Security. | Syft, cdxgen |

</details>

<details open>
<summary><b>STO concepts</b></summary>

| Term | Meaning |
| --- | --- |
| Target | What is scanned. Types: `repository` (code), `container` (an image), `instance` (a running app), `configuration` (cloud config). |
| Variant | One version of a target: a branch for code, a tag or digest for an image. |
| Baseline | The variant other scans are compared with, usually `main` or the release tag. |
| New vs existing | New means found in this variant but not in the baseline. Lets you block what a change introduced, not the backlog. |
| Scan mode | How STO gets results: orchestration, extraction or ingestion. See [Scan modes](#scan-modes). |
| Normalization | Mapping every tool's severity onto Critical, High, Medium, Low and Info. |
| Deduplication | Merging the same issue found by several scanners, or in several places, into one issue. |
| Occurrence | One location of an issue: a file and line, or a package path. |
| `fail_on_severity` | Step setting. Fails the step if an issue at or above that severity is found. |
| Output variables | Counts every scan step exports (`CRITICAL`, `HIGH`, `NEW_CRITICAL` and so on) for later steps and conditions. |
| Exemption | An approved, time-limited decision to ignore an issue, with a reason and an audit record. |
| OPA policy | A rule written in Rego that Harness checks against scan results. |

</details>

## Capabilities at a glance

| Capability | What it gives you |
| --- | --- |
| Scanner orchestration | Dozens of built-in scanner steps across SAST, SCA, secrets, IaC, container and DAST, configured in the pipeline. |
| Custom ingestion | Bring results from any tool that writes SARIF or STO JSON. |
| Normalization and deduplication | One severity scale and one issue per real problem, whatever the tool. |
| Baselines | Separate "issues this change introduced" from "issues already in production". |
| Vulnerabilities view | Every issue from every scanner in a run, filterable, with occurrences and references. |
| Dashboards | Trends by severity, scanner, target and team over time; custom dashboards on the same data. |
| Gates | Fail a step, branch on output variables, or pause for an approval. |
| OPA policies | Central security rules enforced on every pipeline in an org or account. |
| Exemptions | Request, approve and expire risk acceptances, with a full audit trail. |
| AI remediation | Explanations, suggested fixes and pull requests created by Harness AI. |
| AI triage | Likely false positives flagged with reasoning. |
| Jira | Tickets created from issues, linked back to Harness. |
| RBAC and audit | Separate developer and SecOps roles, standard Harness RBAC and audit trail. |

## Scanning

### What you can scan

```mermaid
flowchart LR
    subgraph left["Shift left: before build"]
        direction TB
        r1["Source code<br/>SAST"]
        r2["Dependencies<br/>SCA"]
        r3["Secrets"]
        r4["Infrastructure as code"]
    end
    subgraph mid["At build"]
        direction TB
        c1["Container images"]
        c2["SBOM"]
    end
    subgraph right["After deploy"]
        direction TB
        d1["Running app and APIs<br/>DAST"]
    end
    left --> mid --> right
```

Running scans in parallel in one stage keeps the time to roughly that of the slowest scanner. Container
scans run after the image is built, and DAST runs against a deployed or temporary instance of the app.

### Scan modes

| Mode | Who runs the scanner | Typical use |
| --- | --- | --- |
| Orchestration | STO runs it as a pipeline step. | Open source scanners, and commercial CLIs such as Snyk or SonarQube scanner. |
| Extraction | The tool already scanned elsewhere. STO pulls the results from its server. | SonarQube, Snyk, Checkmarx, Veracode, Prisma Cloud servers you already run. |
| Ingestion | You run the tool your own way and STO reads the output file. | Any tool with SARIF or JSON output, including in-house scanners. |

### Controlling a scan step

Each scan step takes a few common settings:

- the target name and variant, which can be detected automatically from the repo and branch, or the image
  and tag
- `fail_on_severity`, to fail the step at or above a severity (`none` to never fail)
- tool-specific options: rule sets, exclusions, extra CLI arguments
- log level and timeout

## Targets, variants and baselines

Every scan is filed against a target and a variant:

```mermaid
flowchart TB
    t["Target: payments-service repository"]
    t --> m["Variant: branch main<br/>(baseline)"]
    t --> f1["Variant: branch feature/login"]
    t --> f2["Variant: branch fix/cve-123"]
    i["Target: payments-service image"]
    i --> l["Variant: tag 1.4.0<br/>(baseline)"]
    i --> l2["Variant: tag 1.4.1-rc1"]
```

### What the baseline is for

The baseline is your reference point, usually what is in production or about to be. After each scan, STO
compares every issue with the baseline's latest scan and puts it in one of two lists:

| List in the Vulnerabilities tab | Meaning | Who cares |
| --- | --- | --- |
| Only in *target:variant* | Not in the baseline, so this change introduced it. Counted in `NEW_CRITICAL`, `NEW_HIGH` and so on. | The developer who made the change |
| Common to *target:baseline* | Already in the baseline. Backlog, not caused by this change. | The security team, through dashboards |

When the scan is of the baseline itself, or no baseline is set, STO compares with the previous scan of the
same variant instead.

```mermaid
flowchart LR
    s["Scan of feature/login<br/>11 issues"] --> cmp{"In baseline main?"}
    cmp -- "No: 1 issue" --> n["New<br/>block the merge"]
    cmp -- "Yes: 10 issues" --> e["Existing<br/>tracked on dashboards"]
```

### How the baseline is chosen

| Method | How it works | Good for |
| --- | --- | --- |
| Fixed | Pick one scanned variant, such as `main`, on the Test Targets page. | Teams with one long-lived main branch. |
| RegEx per target | The baseline is the most recently scanned variant whose name matches, for example `^release-\d+$`. | Teams that cut a new release branch or tag each sprint. |
| Default RegEx | Applies to every new target of a type. Set at account, org or project level. | Consistency across many teams. |

Built-in defaults: `main` or `master` for repositories, and `latest` or the most recently scanned semantic
version (such as `1.2.3` or `v1.15.4`) for images. Running apps and configurations have no default.

> [!TIP]
> Every target needs a baseline. Without one, there is no new-versus-existing split, dashboards and the
> overview page have nothing to show for that target, and AI remediation agents do not run for it.

## From raw output to one list of issues

```mermaid
flowchart LR
    a["Trivy: CVE-2024-1234<br/>severity HIGH"] --> n["Normalize"]
    b["Grype: CVE-2024-1234<br/>severity 7.5"] --> n
    c["Snyk: CVE-2024-1234<br/>severity high"] --> n
    n --> d["Deduplicate"]
    d --> one["One issue: CVE-2024-1234<br/>High · 3 scanners · 2 occurrences"]
```

What you get:

- One severity scale across every tool: Critical, High, Medium, Low, Info.
- One issue per real problem, with every scanner that reported it and every place it occurs.
- For each issue: description, CVE or rule ID, CVSS and EPSS where available, whether it is in the CISA KEV
  list, fixed version when known, and reference links.

Where to look:

| View | Shows |
| --- | --- |
| Vulnerabilities tab (each execution) | All issues found in that run, split into new and existing. Filter by severity, scanner, target and scan type. |
| Issues and STO Overview | Issues across all baseline targets in the project. |
| Test Targets | Every target, its variants and its baseline. |
| Exemptions | Pending, approved, rejected and expired exemptions. |
| Security Testing dashboards | Trends over time. Build custom dashboards on the same data. |

## Governance: gates and policies

Pick the lightest control that does the job:

| Control | Where | Example |
| --- | --- | --- |
| `fail_on_severity` | Scan step | Fail on any critical. |
| Conditions on output variables | Stage or step `when` | Run an approval only if `NEW_CRITICAL > 0`. |
| Approval | Stage or step | Security sign-off in Harness, Jira or ServiceNow. |
| OPA policy | Account, org or project policy set | "No critical CVE with a fix available", "block these CVE IDs", "block issues older than 30 days". Warn or block. |

A typical gate flow:

```mermaid
flowchart LR
    scan["Scans finish"] --> pol{"OPA policy<br/>passes?"}
    pol -- "No" --> fail(["Pipeline blocked<br/>with the reason"])
    pol -- "Yes" --> newc{"New criticals?"}
    newc -- "None" --> go(["Release continues"])
    newc -- "Some" --> appr["Security approval"]
    appr -- "Approve" --> go
    appr -- "Reject" --> stop(["Pipeline stops"])
```

> [!TIP]
> Gate on new issues first, so teams aren't blocked by the backlog. Tighten to all criticals once the
> backlog is under control, and move the rule to an org-level OPA policy so every team gets it.

## Exemptions

An exemption records a decision not to fix an issue, for now, with a reason someone signed off on.

```mermaid
sequenceDiagram
    autonumber
    actor Dev as Developer
    participant STO as Harness STO
    actor Sec as Security team
    Dev->>STO: Request exemption with reason, scope and duration
    STO->>Sec: Exemption waiting for review
    alt Approved
        Sec->>STO: Approve
        STO-->>Dev: Issue marked exempted
        Note over STO: No longer counts towards<br/>fail_on_severity or OPA checks
    else Rejected
        Sec->>STO: Reject with comment
        STO-->>Dev: Issue still counts
    end
    Note over STO: On expiry, the issue counts again
```

| Part | Options |
| --- | --- |
| Reason | False positive, compensating control, acceptable risk, fix not available, and others, plus a free-text note |
| Scope | This target only, or wider (pipeline, project, org or account), depending on who approves |
| Duration | A preset period, a custom date, or no expiry |
| Requests | One issue at a time or in bulk from the Vulnerabilities tab |
| Audit | Who asked, who approved, when, and why, kept with the issue |

## AI remediation and triage

| | What it does | Where you see it |
| --- | --- | --- |
| Remediation guidance | Explains an issue in plain language and suggests a code change or version upgrade, which you can edit. | Issue details, with an option to open a PR |
| Remediation agent | Runs after a scan on a baseline variant and opens fix pull requests by itself. Handles code findings (SAST, secrets) and dependency upgrades (SCA, container libraries). | PRs in your Git provider, and agent activity on each issue |
| Triage agent | Reviews findings and flags likely false positives, with its reasoning. | Triage notes on the issue, ready to turn into an exemption |

The remediation loop:

```mermaid
sequenceDiagram
    autonumber
    participant Git
    participant Pipe as Harness pipeline
    participant STO
    participant AI as Remediation agent
    Git->>Pipe: Push to the baseline branch
    Pipe->>STO: Scan results
    STO->>AI: Fixable issues
    AI->>Git: Pull request, e.g. upgrade a vulnerable library
    Git->>Pipe: PR build runs the scans again
    Pipe->>STO: Issue gone, marked remediated
```

Agent settings you control:

- which scan types and severities it works on, and which projects and targets
- how far an upgrade may go: patch, minor or major
- whether to skip unreachable code, or focus on exploitable or CISA KEV issues
- whether a validation pipeline must pass before the PR opens
- which LLM connector and Git connector it uses

> [!NOTE]
> Agents act on baseline variants only. They make a few focused PRs per run, often one per library, and
> leave findings with no published fix or a breaking upgrade for manual review, with the reason.

## Integrations, access control and infrastructure

| Area | Supported |
| --- | --- |
| Git providers | GitHub, GitLab, Bitbucket, Azure Repos, Harness Code |
| Ticketing | Jira tickets from issues, linked back to Harness |
| Notifications | Pipeline notifications by email, Slack, Microsoft Teams or webhook |
| Supply chain | SBOM, SLSA provenance and policy checks with Harness Supply Chain Security |
| Access control | Built-in roles: Security Testing Developer (run scans, view issues, request exemptions) and Security Testing SecOps (also approve exemptions, manage settings). Standard Harness RBAC, resource groups and audit trail. |
| Build infrastructure | Harness Cloud, Kubernetes, VMs on AWS, Azure or GCP, and local Docker runners. Scanner images can come from your own registry. |
| Deployment | Harness SaaS and Self-Managed Enterprise Edition, including offline installs. Harness AI features need SaaS, and SaaS-based scanners need network access to their service. |

## Getting started

```mermaid
flowchart LR
    p1["1 · Start small<br/>one repo, free scanners"] --> p2["2 · Observe<br/>fail_on_severity: none"]
    p2 --> p3["3 · Set baselines"]
    p3 --> p4["4 · Gate new issues"]
    p4 --> p5["5 · Scale with OPA"]
    p5 --> p6["6 · Turn on AI fixes"]
    p6 --> p7["7 · Add the tools<br/>you already own"]
```

1. Pick one repository. Start with free scanners that need no server, such as Gitleaks, Semgrep, OSV Scanner
   and Trivy.
2. Add the scan steps with automatic target detection, and keep `fail_on_severity: none` for the first few
   runs. Agree with the security team what should block a release.
3. Check the baseline for each target on the Test Targets page.
4. Gate on new criticals first, then tighten.
5. Move the rule into an OPA policy at org or account level.
6. Turn on AI remediation where teams are ready to review bot PRs.
7. Add the commercial scanners you already pay for, so their results join the same list.

## See it live

A working example runs secrets, SAST, SCA, IaC and container scans, generates an SBOM and has a
security approval gate:

- Pipeline: [STO Security Demo](https://app.harness.io/ng/account/jDOmhrFmSOGZJ1C91UC_hg/all/orgs/testprameet/projects/testproj/pipelines/sto_security_demo/pipeline-studio) (needs access to the demo account)
- Source repo: [prameetu20codes/harness-release-demo](https://github.com/prameetu20codes/harness-release-demo/tree/sto-demo), branch `sto-demo`
- Harness docs: [Scan code end to end with STO](https://developer.harness.io/security-testing-orchestration/use-sto/scan-code-end-to-end-with-sto)

## FAQ

<details>
<summary><b>Do we have to replace our current scanners?</b></summary>

No. STO runs or reads the tools you already use. Keep the licences and see their results in the same view.
</details>

<details>
<summary><b>How is this different from running a scanner in a script step?</b></summary>

A script gives you a log and an exit code. An STO step sends results to Harness, where they are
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
in your network, run the same steps on your own Kubernetes or VM infrastructure.
</details>

<details>
<summary><b>Why did the AI open fewer PRs than there are findings?</b></summary>

Agents work on baseline variants, group fixes per library, stay within the allowed upgrade level, and skip
findings with no published fix. The rest are listed for manual review.
</details>

<details>
<summary><b>Does it work with SonarQube Cloud in any region?</b></summary>

Yes. Use `https://sonarcloud.io` (EU) or `https://sonarqube.us` (US) as the server URL, and turn off
Automatic Analysis in SonarQube for projects scanned from the pipeline.
</details>
