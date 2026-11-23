import { Controller, Module } from '@nestjs/common';

function build(): unknown[] {
    return [];
}

@Module({
    controllers: build(),
})
export class AppModule {}

@Controller()
export class My<caret>Controller {}
