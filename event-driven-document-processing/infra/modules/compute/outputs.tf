output "lambda_function_name" {
  value = aws_lambda_function.processor.function_name
}

output "lambda_function_arn" {
  value = aws_lambda_function.processor.arn
}

output "lambda_execution_role_arn" {
  value = aws_iam_role.processor.arn
}
