import { Controller, DynamicModule, Module } from '@nestjs/common';

@Module({ imports: [NewTestModule] })
export class SessionModule {
    static forRoot(): DynamicModule {
        return {
            module: SessionModule,
            controllers: [TestController],
        };
    }
}

@Controller()
export class TestController {}
