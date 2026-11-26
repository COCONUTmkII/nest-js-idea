import { Controller, DynamicModule, Module } from '@nestjs/common';

@Module({})
export class SessionModule {
    static forRoot(): DynamicModule {
        const result = {
            module: SessionModule,
            controllers: [],
        };
        return result;
    }
}

@Controller()
export class Test<caret>Controller {}
