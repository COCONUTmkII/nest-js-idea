import { Module } from '@nestjs/common';
import { APP_GUARD } from '@nestjs/core';
import { JwtGuard } from './jwt.guard';

@Module({
    providers: [{ provide: APP_GUARD, useValue: new JwtGuard() }],
})
export class AppModule {}
