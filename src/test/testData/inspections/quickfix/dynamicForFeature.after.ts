import { Controller, DynamicModule, Module } from '@nestjs/common';

@Module()
export class SessionModule {
    static forRoot(): DynamicModule {
        return {
            module: SessionModule,
            controllers: [TestController],
        };
    }

    static forFeature(): DynamicModule {
        return {
            module: SessionModule,
        };
    }
}

@Controller()
export class TestController {}
