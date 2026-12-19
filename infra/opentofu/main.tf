# Deploys the LMS application tier into an existing Kubernetes cluster (on-prem or cloud).
# Stateful services are provisioned separately (managed DB/cache/broker or operators) and referenced via variables.
terraform {
  required_version = ">= 1.8"
  required_providers {
    kubernetes = { source = "hashicorp/kubernetes", version = "~> 2.35" }
    helm       = { source = "hashicorp/helm", version = "~> 2.17" }
  }
}

provider "kubernetes" { config_path = var.kubeconfig }
provider "helm" {
  kubernetes {
    config_path = var.kubeconfig
  }
}

resource "kubernetes_namespace" "lms" {
  metadata {
    name   = var.namespace
    labels = { "pod-security.kubernetes.io/enforce" = "restricted" }
  }
}

# Secrets are injected from the pipeline's secret store (never committed). Prefer External Secrets Operator in production.
resource "kubernetes_secret" "app" {
  metadata {
    name      = "lms-secrets"
    namespace = kubernetes_namespace.lms.metadata[0].name
  }
  data = {
    DB_PASSWORD             = var.db_password
    RABBITMQ_PASSWORD       = var.rabbitmq_password
    S3_ACCESS_KEY           = var.s3_access_key
    S3_SECRET_KEY           = var.s3_secret_key
    PLAYBACK_SIGNING_KEY    = var.playback_signing_key
    RAZORPAY_KEY_ID         = var.razorpay_key_id
    RAZORPAY_KEY_SECRET     = var.razorpay_key_secret
    RAZORPAY_WEBHOOK_SECRET = var.razorpay_webhook_secret
  }
}

resource "helm_release" "lms" {
  name      = "lms"
  namespace = kubernetes_namespace.lms.metadata[0].name
  chart     = "${path.module}/../helm/lms"
  values = [yamlencode({
    image   = { registry = var.image_registry, tag = var.image_tag }
    config  = merge(yamldecode(file("${path.module}/../helm/lms/values.yaml")).config, var.config_overrides)
    ingress = { enabled = true, className = "nginx", host = var.host, tlsSecret = var.tls_secret, annotations = {} }
  })]
  depends_on = [kubernetes_secret.app]
}
