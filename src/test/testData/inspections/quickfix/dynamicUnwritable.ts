import { Controller, DynamicModule, Module } from '@nestjs/common';

function build(): unknown[] {
    return [];
}

@Module({
    controllers: build(),
})
export class TestModule {
    static forRoot(): DynamicModule {
        return {
            module: TestModule,
            controllers: [],
        };
    }
}

@Controller()
export class Test<caret>Controller {}
