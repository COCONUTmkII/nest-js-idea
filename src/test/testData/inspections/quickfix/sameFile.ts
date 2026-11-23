import { Controller, Module } from '@nestjs/common';

@Module()
export class AppModule {}

@Controller()
export class My<caret>Controller {}
