# Chapter 9 — Deploying SettleSafe on Kubernetes

**Code snapshot:** `ch09-kubernetes-deployment` (tag after the chapter is complete)

**Lab command:** `./labs/ch09-kubernetes-deployment/run.sh up`

## Chapter goal

Deploy the existing SettleSafe idea as a small, long-running Java service and learn how Kubernetes keeps it available and limits what it can do. This is an infrastructure chapter: it uses core Java's built-in HTTP server and Kubernetes manifests, without adding Spring or a crypto provider.

By the end, readers can:

- distinguish a container image, Pod, Deployment, and Service;
- use a ConfigMap for non-sensitive runtime settings;
- read startup, liveness, and readiness probe behavior;
- inspect replica replacement and a rollout that cannot become ready;
- apply basic resource limits and the Restricted Pod Security profile; and
- explain where ingress TLS, service-to-service trust, and secret ownership belong in a PQC migration.

## Big idea: Kubernetes restarts and routes; it does not secure application traffic by itself

The Deployment declares the desired number of SettleSafe Pods. The kubelet restarts a container when its liveness check fails, and a Service sends requests only to ready Pods. A Service gives clients a stable in-cluster name; it does not authenticate a client or encrypt traffic. TLS, authorization, certificate renewal, and key distribution remain explicit design choices.

The manifest runs two replicas of one educational service on one local control-plane node. That demonstrates reconciliation and routing, not high availability: the replicas still share one node and one local cluster.

The status `curl` is only a reachability check. The Kubernetes learning comes from inspecting the desired and ready replica counts, deleting a Pod to watch the Deployment replace it, and breaking readiness to see the Service keep routing to healthy Pods.

## Coverage map

| Covered here | Deferred |
| --- | --- |
| Local kind cluster, image build and load, namespace, Deployment, and ClusterIP Service | Managed Kubernetes and cloud load balancers |
| ConfigMap, service account with no mounted API token, health probes, and resource bounds | External secret managers, CSI drivers, and rotation automation |
| Non-root UID, read-only root filesystem, dropped capabilities, and Restricted Pod Security | NetworkPolicy enforcement and service-mesh policy |
| Local port-forward for a developer test | Ingress/Gateway controller installation, public DNS, and edge TLS termination |
| Where certificates and PQC-capable TLS fit in a deployment architecture | Production CA ownership, certificate issuance, and fleet-wide PQC rollout |

## In the wild

Kubernetes is a common production runtime for containerized applications. The CNCF's 2025 Annual Cloud Native Survey, published in January 2026, reports that 82% of surveyed container users deployed Kubernetes in production. That statistic describes the survey respondents, not every organization or every application. [CNCF survey](https://www.cncf.io/reports/the-cncf-annual-cloud-native-survey/)

PQC does not come from Kubernetes itself. A future migration may need to account for TLS between API clients and the control plane, ingress or gateway termination, service meshes, certificate issuers, secret-encryption providers, and image-signing or verification systems. Their algorithms and interoperability depend on the specific cluster, versions, and managed services. Treat these as migration areas to assess, not as built-in Kubernetes PQC features.

**Checked 2026-12-12.** The local lab pins `kind` v0.33.0, its Kubernetes v1.37.0 node image by digest, and `kubectl` v1.37.4. Kubernetes v1.37.4 was the latest patch release on the check date. [Kubernetes releases](https://kubernetes.io/releases/), [kind quick start](https://kind.sigs.k8s.io/docs/user/quick-start/)

## SettleSafe story

Chapter 9 gives SettleSafe a small operational surface: `GET /api/v1/status`, `/health/live`, and `/health/ready`. The new long-running service is built with `com.sun.net.httpserver.HttpServer`. Kubernetes injects the port and milestone from a ConfigMap, keeps two replicas behind a ClusterIP Service, and probes the health routes.

The Pod does not need to call the Kubernetes API, so the manifest disables service-account-token mounting. The API handles synthetic status data only; no payout credential or private key is needed by this lab.

## Hands-on lab

### Prerequisites

- Docker with Docker Compose v2 available and running.
- Git, Bash, `curl`, and a SHA-256 utility (`shasum` on macOS or `sha256sum` on Linux).
- Internet access for the Java build, pinned kind and kubectl binaries, and the Kubernetes node image.
- Allocate about 6 GB of memory and 10 GB of free disk to Docker for this chapter's local cluster, image, and build cache.
- The helper supports macOS and Linux, including WSL2. It downloads the CLI tools and stores an isolated kubeconfig under `.tools/ch09/`; Java, Maven, kind, and kubectl do not need to be installed on the host, and the helper does not change the user's default Kubernetes context.

From the repository root, create the cluster, build and load the SettleSafe image, apply the manifests, and wait for rollout:

```sh
./labs/ch09-kubernetes-deployment/run.sh up
```

In a second terminal, start the port-forward and leave it running:

```sh
./labs/ch09-kubernetes-deployment/run.sh port-forward
```

In another terminal, call the local API and health routes:

```sh
curl --fail http://127.0.0.1:18080/api/v1/status
curl --fail http://127.0.0.1:18080/health/live
curl --fail http://127.0.0.1:18080/health/ready
```

Check the requested and ready replicas, Pods, and Service:

```sh
./labs/ch09-kubernetes-deployment/run.sh status
```

Expected status response:

```json
{"application":"SettleSafe","javaFeatureVersion":25,"message":"Kubernetes deployment is running","milestone":"ch09-kubernetes"}
```

See the [captured Kubernetes deployment output](../../docs/outputs/ch09-kubernetes-deployment.md), including the readiness failure and recovery check.

The loopback port-forward is for local development. The application Service is `ClusterIP`; it is reachable from workloads in the cluster at `http://settlesafe.settlesafe.svc.cluster.local:8080`. The lab does not expose a public ingress.

### Observe reconciliation and security controls

**What this teaches:** the Deployment stores a desired count of two replicas. Deleting one Pod does not reduce that desired count; the Deployment controller creates a replacement. The Service routes to ready Pods while that replacement starts. The port-forward and status response alone do not demonstrate this controller behavior.

Use the context-scoped kubectl binary downloaded by the helper:

```sh
./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe get deployment,pods,service
./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe describe deployment settlesafe
```

First, inspect the two running Pods:

```sh
./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe get pods
```

In a separate terminal, watch Pod changes:

```sh
./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe get pods --watch
```

While that watch is running, delete one Pod by copying one of its names from the initial Pod list:

```sh
POD_TO_DELETE=$(./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe get pods -o jsonpath='{.items[0].metadata.name}')
echo "Deleting $POD_TO_DELETE"
./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe delete pod "$POD_TO_DELETE"
```

While the deleted Pod is being replaced, check that the other ready Pod still serves the status request from the terminal where the port-forward is running:

```sh
curl --fail http://127.0.0.1:18080/api/v1/status
```

The watch should show the old Pod terminating and a replacement moving through `Pending`, `ContainerCreating`, and `Running` before it becomes `1/1` ready. Wait until two Pods show `1/1` in the `READY` column, then stop the watch with Ctrl-C. This demonstrates Pod replacement and readiness-based routing in this one-node lab; it does not demonstrate node failure tolerance.

To see readiness stop a bad rollout, temporarily make the container listen on a port that does not match the probe and Service:

```sh
./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe set env deployment/settlesafe SETTLESAFE_PORT=8081
./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe get pods --watch
```

The new Pod should fail its probes and remain unready, so the Service does not route requests to it and the rollout does not finish. Remove the temporary environment override; the ConfigMap then supplies port 8080 again:

```sh
./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe set env deployment/settlesafe SETTLESAFE_PORT-
./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe rollout status deployment/settlesafe --timeout=120s
```

The image has a read-only root filesystem. The application user also runs without Linux capabilities and cannot escalate privileges. `kubectl describe pod` shows the probes, resource requests/limits, image, and security settings that Kubernetes received.

### Where TLS, ingress, and secrets fit

The lab keeps the status API on cluster-internal HTTP so readers can focus on Kubernetes objects. In a deployment that receives external traffic, an ingress or Gateway controller may terminate TLS at the edge; the application can instead terminate TLS itself, or both hops can use TLS. Certificate ownership follows the component that terminates each TLS connection: that owner needs issuance, renewal, trust, and reload behavior. A Kubernetes `Ingress` resource alone does not install a controller or issue a certificate.

For service-to-service traffic, a ClusterIP Service supplies discovery and routing. It does not provide mutual authentication, confidentiality, or authorization. Those controls may live in application TLS, a service mesh, or another platform layer; verify the actual policy and negotiated algorithms on each hop.

This app needs no secret, so the lab does not create a dummy Kubernetes Secret. Kubernetes Secret values are base64-encoded, and are not encrypted at rest by default. Production use needs narrowly scoped RBAC, encryption-at-rest configuration, careful handling in logs and manifests, and a deliberate certificate or external-secret lifecycle. Do not commit a real Secret manifest. [Kubernetes Secret good practices](https://kubernetes.io/docs/concepts/security/secrets-good-practices/)

## What can go wrong

- **A Pod is Running but not Ready.** `Running` is a container state, not proof that the Service may route traffic. Inspect `kubectl describe pod` and the readiness probe path/port.
- **The rollout hangs after the wrong-port exercise.** This is expected: the new Pod never becomes ready. Remove the temporary override with `kubectl set env deployment/settlesafe SETTLESAFE_PORT-`; the ConfigMap then restores port 8080.
- **The Service has no endpoints.** Check the Pod labels against the Service selector, then inspect readiness and `kubectl get endpointslices -n settlesafe`.
- **The image reports `ErrImageNeverPull`.** The image must be loaded into the named kind cluster. Rerun `./labs/ch09-kubernetes-deployment/run.sh up` to rebuild and load it.
- **The port-forward cannot bind.** Port 18080 may already be in use. Stop the other process or change the local port in the port-forward command; the Service remains on port 8080.
- **A Kubernetes Secret appears confidential because it is base64.** Base64 is encoding, not encryption. Apply cluster-side access and encryption controls and use an approved external secret lifecycle where required.
- **A service has a ClusterIP, so the reader assumes it is encrypted.** Service discovery does not encrypt or authenticate. Select and verify TLS or another transport-security mechanism separately.
- **The two replicas are described as highly available.** Both are on one local control-plane node. Production availability needs suitable multi-node placement, disruption planning, capacity, and tested recovery.
- **The pod uses PQC because the application uses PQC elsewhere.** Kubernetes does not automatically change TLS, certificate signatures, or trust policy for this workload. Inventory the actual TLS endpoints and their implementations.

## Clean up

Stop the port-forward with Ctrl-C, then delete only the Chapter 9 kind cluster:

```sh
./labs/ch09-kubernetes-deployment/run.sh down
```

This leaves other Docker containers and Kubernetes contexts untouched. The downloaded helper binaries remain under ignored `.tools/ch09/` for reuse; remove that directory if you want to delete them.

## Confidence check

1. What does the Deployment reconcile, and what does the Service select?
2. Why is readiness different from liveness?
3. What does a Service account token allow a Pod to do, and why is it disabled here?
4. Where would the certificate and private key live if an ingress controller terminated TLS? What changes if the application terminates TLS?
5. Why does a ClusterIP Service not satisfy a requirement for authenticated, encrypted service-to-service traffic?
6. What Kubernetes and network behavior must be added before calling two replicas highly available?

## Go deeper in a later edition

Compare a managed Kubernetes service, ingress/Gateway controllers, external secret stores, cert-manager and renewal, NetworkPolicy enforcement by different CNIs, workload identity, service-mesh mTLS, multi-zone scheduling, autoscaling, and a PQC-capability matrix for control-plane and data-plane TLS endpoints.

## References

- [Kubernetes 1.37 releases](https://kubernetes.io/releases/1.37/)
- [kind quick start](https://kind.sigs.k8s.io/docs/user/quick-start/)
- [kind v0.33.0 release](https://github.com/kubernetes-sigs/kind/releases/tag/v0.33.0)
- [Kubernetes startup, liveness, and readiness probes](https://kubernetes.io/docs/tasks/configure-pod-container/configure-liveness-readiness-startup-probes/)
- [Kubernetes application security checklist](https://kubernetes.io/docs/concepts/security/application-security-checklist/)
- [Kubernetes Secret good practices](https://kubernetes.io/docs/concepts/security/secrets-good-practices/)
- [CNCF Annual Cloud Native Survey](https://www.cncf.io/reports/the-cncf-annual-cloud-native-survey/)
