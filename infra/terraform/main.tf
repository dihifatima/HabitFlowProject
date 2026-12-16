# IaC minimal : crée le namespace et le secret de la base dans le cluster Kubernetes.
terraform {
  required_providers {
    kubernetes = { source = "hashicorp/kubernetes", version = "~> 2.33" }
  }
}

provider "kubernetes" {
  config_path    = pathexpand(var.kubeconfig_path)
  config_context = "docker-desktop"
}

variable "kubeconfig_path" {
  type    = string
  default = "~/.kube/config"
}

variable "db_password" {
  type      = string
  sensitive = true
}

resource "kubernetes_namespace" "habitflow" {
  metadata { name = "habitflow" }
}

resource "kubernetes_secret" "db" {
  metadata {
    name      = "hf-db"
    namespace = kubernetes_namespace.habitflow.metadata[0].name
  }
  data = {
    POSTGRES_DB       = "habitflow"
    POSTGRES_USER     = "hf"
    POSTGRES_PASSWORD = var.db_password
  }
}
