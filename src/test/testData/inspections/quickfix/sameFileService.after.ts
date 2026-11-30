import { Injectable, Module } from '@nestjs/common';

@Module({
    imports: [],
    providers: [MyService]
})
export class AppModule {}

@Injectable()
export class MyService {}
