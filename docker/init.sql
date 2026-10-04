-- SQL AI Test Database Initialization Script
-- Automatically executed on container startup when the volume is first created

CREATE DATABASE IF NOT EXISTS `sqlai_db`;
USE `sqlai_db`;

-- Drop existing tables if re-initializing
DROP TABLE IF EXISTS `order_items`;
DROP TABLE IF EXISTS `orders`;
DROP TABLE IF EXISTS `customers`;
DROP TABLE IF EXISTS `employees`;
DROP TABLE IF EXISTS `departments`;

-- 1. Departments Table
CREATE TABLE `departments` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `name` VARCHAR(100) NOT NULL,
    `location` VARCHAR(100) DEFAULT 'Headquarters',
    `created_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Employees Table (with Foreign Key to Departments)
CREATE TABLE `employees` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `first_name` VARCHAR(50) NOT NULL,
    `last_name` VARCHAR(50) NOT NULL,
    `email` VARCHAR(100) NOT NULL UNIQUE,
    `salary` DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    `department_id` INT,
    `hire_date` DATE NOT NULL,
    `created_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX `idx_emp_department` (`department_id`),
    INDEX `idx_emp_name` (`last_name`, `first_name`),
    CONSTRAINT `fk_employee_department` FOREIGN KEY (`department_id`) 
        REFERENCES `departments` (`id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Customers Table
CREATE TABLE `customers` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `first_name` VARCHAR(50) NOT NULL,
    `last_name` VARCHAR(50) NOT NULL,
    `email` VARCHAR(100) NOT NULL UNIQUE,
    `phone` VARCHAR(20) DEFAULT NULL,
    `address` VARCHAR(255) DEFAULT NULL,
    `city` VARCHAR(100) DEFAULT NULL,
    `country` VARCHAR(50) DEFAULT 'USA',
    `created_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX `idx_cust_email` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Orders Table (with Foreign Key to Customers)
CREATE TABLE `orders` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `customer_id` INT NOT NULL,
    `order_date` TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    `status` ENUM('PENDING', 'PROCESSING', 'SHIPPED', 'DELIVERED', 'CANCELLED') DEFAULT 'PENDING',
    `total_amount` DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    INDEX `idx_orders_customer` (`customer_id`),
    INDEX `idx_orders_status` (`status`),
    CONSTRAINT `fk_orders_customer` FOREIGN KEY (`customer_id`) 
        REFERENCES `customers` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Order Items Table (with Foreign Key to Orders)
CREATE TABLE `order_items` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `order_id` INT NOT NULL,
    `product_name` VARCHAR(150) NOT NULL,
    `quantity` INT NOT NULL DEFAULT 1,
    `unit_price` DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    INDEX `idx_items_order` (`order_id`),
    CONSTRAINT `fk_items_order` FOREIGN KEY (`order_id`) 
        REFERENCES `orders` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Seed Data: Departments
INSERT INTO `departments` (`name`, `location`) VALUES
('Engineering', 'San Francisco'),
('Product & Design', 'San Francisco'),
('Sales & Marketing', 'New York'),
('Customer Support', 'Austin'),
('Finance & Operations', 'Chicago');

-- Seed Data: Employees
INSERT INTO `employees` (`first_name`, `last_name`, `email`, `salary`, `department_id`, `hire_date`) VALUES
('Alice', 'Johnson', 'alice.johnson@example.com', 95000.00, 1, '2022-03-15'),
('Bob', 'Smith', 'bob.smith@example.com', 82000.00, 1, '2022-06-01'),
('Claire', 'Dubois', 'claire.dubois@example.com', 88000.00, 2, '2021-11-20'),
('David', 'Miller', 'david.miller@example.com', 75000.00, 3, '2023-01-10'),
('Emma', 'Wilson', 'emma.wilson@example.com', 62000.00, 4, '2023-05-18'),
('Frank', 'Brown', 'frank.brown@example.com', 79000.00, 5, '2020-08-01');

-- Seed Data: Customers
INSERT INTO `customers` (`first_name`, `last_name`, `email`, `phone`, `address`, `city`, `country`) VALUES
('John', 'Doe', 'john.doe@gmail.com', '+1-555-0101', '123 Market St', 'San Francisco', 'USA'),
('Jane', 'Roe', 'jane.roe@yahoo.com', '+1-555-0102', '456 Oak Avenue', 'Seattle', 'USA'),
('Carlos', 'Santana', 'carlos.s@gmail.com', '+1-555-0103', '789 Pine Road', 'Austin', 'USA'),
('Yuki', 'Tanaka', 'yuki.tanaka@corp.jp', '+81-3-1234-5678', '1-2-3 Shibuya', 'Tokyo', 'Japan'),
('Sophie', 'Martin', 'sophie.martin@orange.fr', '+33-1-4268-5555', '12 Rue de Rivoli', 'Paris', 'France');

-- Seed Data: Orders
INSERT INTO `orders` (`customer_id`, `order_date`, `status`, `total_amount`) VALUES
(1, '2026-09-10 14:22:00', 'DELIVERED', 1249.98),
(2, '2026-09-15 09:11:00', 'SHIPPED', 349.50),
(1, '2026-09-28 18:45:00', 'PROCESSING', 199.99),
(3, '2026-10-01 11:30:00', 'PENDING', 89.95),
(4, '2026-10-02 16:15:00', 'DELIVERED', 599.00);

-- Seed Data: Order Items
INSERT INTO `order_items` (`order_id`, `product_name`, `quantity`, `unit_price`) VALUES
(1, 'UltraWide 34-inch Monitor', 1, 899.99),
(1, 'Mechanical Keyboard RGB', 1, 149.99),
(1, 'Wireless Ergonomic Mouse', 2, 100.00),
(2, 'Noise-Cancelling Headphones', 1, 349.50),
(3, 'USB-C Multiport Docking Station', 1, 199.99),
(4, 'Laptop Stand Aluminum', 1, 89.95),
(5, 'Smart Watch Series 5', 1, 599.00);
