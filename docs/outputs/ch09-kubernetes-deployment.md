# Chapter 9 output: Deploying SettleSafe on Kubernetes

**Command:** `./labs/ch09-kubernetes-deployment/run.sh up`

**Environment:** Docker Desktop; kind v0.33.0; Kubernetes v1.37.0 node image pinned by digest; kubectl v1.37.4; Eclipse Temurin Java feature version 25 in the application image.

**Captured:** 2026-12-12.

The helper built the application image, created the isolated kind cluster, loaded the image, applied the manifests, and waited for the Deployment rollout. The container build ran all 16 Maven tests successfully. The helper uses a separate kubeconfig under ignored `.tools/ch09/` and does not alter the default Kubernetes context.

The initial deployment reached two ready replicas behind a ClusterIP Service:

```text
NAME                         READY   UP-TO-DATE   AVAILABLE
deployment.apps/settlesafe   2/2     2            2

NAME                             READY   STATUS
pod/settlesafe-9b474857f-7t6mr   1/1     Running
pod/settlesafe-9b474857f-kjz8m   1/1     Running

NAME                 TYPE        CLUSTER-IP     PORT(S)
service/settlesafe   ClusterIP   10.96.132.88   8080/TCP
```

The local port-forward returned the service status and health routes:

```text
{"application":"SettleSafe","javaFeatureVersion":25,"message":"Kubernetes deployment is running","milestone":"ch09-kubernetes"}
{"status":"UP"}
{"status":"UP"}
```

The first Pod list below shows the expected result after changing the Deployment's port to 8081: the new Pod stays unready while the two existing Pods remain ready. The API continued to respond through the Service. Removing the temporary environment override restored the ConfigMap's port 8080 and the Deployment returned to 2/2 ready replicas.

```text
NAME                          READY   STATUS
settlesafe-745b94c984-wtcvm   0/1     Running
settlesafe-9b474857f-7t6mr    1/1     Running
settlesafe-9b474857f-kjz8m    1/1     Running

deployment "settlesafe" successfully rolled out
```

## Pod deletion and replacement

**Action:** started a Pod watch, then deleted one of the two ready Pods:

```sh
./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe get pods --watch

POD_TO_DELETE=$(./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe get pods -o jsonpath='{.items[0].metadata.name}')
echo "Deleting $POD_TO_DELETE"
./.tools/ch09/kubectl --kubeconfig .tools/ch09/kubeconfig --context kind-settlesafe -n settlesafe delete pod "$POD_TO_DELETE"
```

The watch showed the Deployment replacing `settlesafe-9b474857f-k4nmh`. The deleted Pod entered termination and then `Error` as it exited; the replacement moved through `Pending` and `ContainerCreating` to `Running` and `1/1` ready. The replacement had a different generated name, `settlesafe-9b474857f-9xlhw`.

The delete command confirmed the requested Pod was removed:

```text
Deleting settlesafe-9b474857f-k4nmh
pod "settlesafe-9b474857f-k4nmh" deleted from settlesafe namespace
```

```text
NAME                         READY   STATUS    RESTARTS   AGE
settlesafe-9b474857f-k4nmh   1/1     Running   0          7m17s
settlesafe-9b474857f-p485j   1/1     Running   0          7m17s
settlesafe-9b474857f-k4nmh   1/1     Terminating   0          7m26s
settlesafe-9b474857f-9xlhw   0/1     Pending       0          0s
settlesafe-9b474857f-9xlhw   0/1     ContainerCreating   0          0s
settlesafe-9b474857f-k4nmh   0/1     Error         0          7m26s
settlesafe-9b474857f-9xlhw   0/1     Running       0          2s
settlesafe-9b474857f-9xlhw   1/1     Running       0          2s
```

The watch may print repeated state updates, and the old Pod's final state can appear as `Error` after it was deliberately deleted. That is the expected termination of the deleted instance; the Deployment's replacement became ready. This demonstrates reconciliation and replica replacement on the single local kind node, not node-failure tolerance.

The lab uses synthetic status data only. The local port-forward is not an ingress, and the ClusterIP Service does not add TLS or client authentication.
