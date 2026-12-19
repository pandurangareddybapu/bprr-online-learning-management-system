variable "kubeconfig" {
  type    = string
  default = "~/.kube/config"
}
variable "namespace" {
  type    = string
  default = "lms"
}
variable "image_registry" { type = string }
variable "image_tag" { type = string }
variable "host" { type = string }
variable "tls_secret" { type = string }
variable "config_overrides" {
  type    = map(string)
  default = {}
}
variable "db_password" {
  type      = string
  sensitive = true
}
variable "rabbitmq_password" {
  type      = string
  sensitive = true
}
variable "s3_access_key" {
  type      = string
  sensitive = true
}
variable "s3_secret_key" {
  type      = string
  sensitive = true
}
variable "playback_signing_key" {
  type      = string
  sensitive = true
}
variable "razorpay_key_id" {
  type      = string
  sensitive = true
  default   = ""
}
variable "razorpay_key_secret" {
  type      = string
  sensitive = true
  default   = ""
}
variable "razorpay_webhook_secret" {
  type      = string
  sensitive = true
  default   = ""
}
