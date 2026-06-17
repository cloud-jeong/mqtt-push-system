import 'reflect-metadata';
import { NestFactory } from '@nestjs/core';
import { ValidationPipe, Logger } from '@nestjs/common';
import { DocumentBuilder, SwaggerModule } from '@nestjs/swagger';
import { AppModule } from './app.module';

async function bootstrap() {
  const app = await NestFactory.create(AppModule, {
    logger: ['log', 'error', 'warn', 'debug'],
  });

  // ── Validation ────────────────────────────────────────
  app.useGlobalPipes(new ValidationPipe({
    whitelist: true,
    transform: true,
    forbidNonWhitelisted: false,
  }));

  // ── CORS ──────────────────────────────────────────────
  app.enableCors();

  // ── Swagger ───────────────────────────────────────────
  const doc = new DocumentBuilder()
    .setTitle('MQTT Push Server')
    .setDescription('K8s 기반 대규모 MQTT Push 서비스 API')
    .setVersion('1.0.0')
    .addTag('Push API')
    .addTag('Health')
    .build();
  SwaggerModule.setup('api', app, SwaggerModule.createDocument(app, doc));

  const port = process.env.PORT ?? 8080;
  await app.listen(port);
  Logger.log(`🚀 Push Server running: http://localhost:${port}`);
  Logger.log(`📋 Swagger UI:          http://localhost:${port}/api`);
}

bootstrap();
