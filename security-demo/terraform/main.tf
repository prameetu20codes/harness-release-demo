# Intentionally insecure Terraform for the STO IaC demo (Checkov). Never applied.
terraform {
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region = "us-east-1"
}

resource "aws_s3_bucket" "catalog_exports" {
  bucket = "product-catalog-exports-demo"
}

resource "aws_s3_bucket_public_access_block" "catalog_exports" {
  bucket                  = aws_s3_bucket.catalog_exports.id
  block_public_acls       = false
  block_public_policy     = false
  ignore_public_acls      = false
  restrict_public_buckets = false
}

resource "aws_security_group" "catalog_ssh" {
  name        = "catalog-ssh"
  description = "SSH for the catalog hosts"

  ingress {
    from_port   = 22
    to_port     = 22
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

resource "aws_db_instance" "catalog" {
  identifier          = "catalog-demo"
  engine              = "postgres"
  instance_class      = "db.t3.micro"
  allocated_storage   = 20
  username            = "catalog_app"
  manage_master_user_password = true
  publicly_accessible = true
  storage_encrypted   = false
  skip_final_snapshot = true
}
