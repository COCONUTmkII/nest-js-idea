import { Controller, Module } from '@nestjs/common';

@Module({controllers: [MyController]})
export class AppModule {}

@Controller()
export class MyController {}
